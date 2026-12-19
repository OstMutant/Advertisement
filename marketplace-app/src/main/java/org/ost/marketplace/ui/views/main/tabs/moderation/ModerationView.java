package org.ost.marketplace.ui.views.main.tabs.moderation;

import com.vaadin.flow.component.Component;
import com.vaadin.flow.component.html.Div;
import com.vaadin.flow.component.html.Span;
import com.vaadin.flow.component.icon.VaadinIcon;
import com.vaadin.flow.component.orderedlayout.VerticalLayout;
import com.vaadin.flow.spring.annotation.SpringComponent;
import com.vaadin.flow.spring.annotation.UIScope;
import jakarta.annotation.PostConstruct;
import jakarta.annotation.PreDestroy;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.ost.marketplace.services.i18n.I18nService;
import org.ost.marketplace.services.security.AccessEvaluator;
import org.ost.marketplace.ui.views.components.buttons.UiIconButton;
import org.ost.marketplace.ui.views.components.buttons.UiTertiaryButton;
import org.ost.marketplace.ui.views.services.NotificationService;
import org.ost.orchestrator.services.FeedbackAccessService;
import org.ost.orchestrator.services.ProviderProfileDisplayEnrichmentService;
import org.ost.orchestrator.services.ProviderProfileReadService;
import org.ost.marketplace.ui.query.QueryBlock;
import org.ost.marketplace.ui.query.QueryStatusBar;
import org.ost.marketplace.ui.query.utils.TimeZoneUtil;
import org.ost.platform.feedback.dto.ModerationQueueFilterDto;
import org.ost.platform.feedback.dto.ModerationQueueItemDto;
import org.springframework.data.domain.Sort;
import org.ost.platform.feedback.model.FeedbackModerationStatus;
import org.ost.platform.feedback.model.ModerationQueueItemType;
import org.ost.platform.providerprofile.dto.ProviderProfileDto;
import org.ost.marketplace.ui.views.components.PaginationBar;
import org.ost.marketplace.ui.views.services.pagination.SettingsPaginationBinding;
import org.ost.platform.user.dto.UserSettingsDto;

import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.function.Consumer;
import java.util.function.Function;
import java.util.stream.Collectors;

import static org.ost.marketplace.services.i18n.I18nKey.FEEDBACK_AUTHOR_UNKNOWN;
import static org.ost.marketplace.services.i18n.I18nKey.MODERATION_BUTTON_APPROVE;
import static org.ost.marketplace.services.i18n.I18nKey.MODERATION_FIELD_AUTHOR;
import static org.ost.marketplace.services.i18n.I18nKey.MODERATION_FIELD_CONTENT;
import static org.ost.marketplace.services.i18n.I18nKey.MODERATION_FIELD_REASON;
import static org.ost.marketplace.services.i18n.I18nKey.MODERATION_FIELD_REPORTED;
import static org.ost.marketplace.services.i18n.I18nKey.MODERATION_FIELD_REPORTED_PROFILE;
import static org.ost.marketplace.services.i18n.I18nKey.MODERATION_FIELD_STATUS;
import static org.ost.marketplace.services.i18n.I18nKey.MODERATION_FIELD_TYPE;
import static org.ost.marketplace.services.i18n.I18nKey.MODERATION_BUTTON_CONFIRM_VIOLATION;
import static org.ost.marketplace.services.i18n.I18nKey.MODERATION_EMPTY;
import static org.ost.marketplace.services.i18n.I18nKey.MODERATION_NOTIFICATION_APPROVED;
import static org.ost.marketplace.services.i18n.I18nKey.MODERATION_NOTIFICATION_CONFIRMED;
import static org.ost.marketplace.services.i18n.I18nKey.MODERATION_NOTIFICATION_ERROR;
import static org.ost.marketplace.services.i18n.I18nKey.MODERATION_NOTIFICATION_LOAD_ERROR;

/** The Moderation tab: a newest-first merged queue of flagged feedback entries and replies, rendered as cards and left empty when access.canView() is false. */
@Slf4j
@SpringComponent
@UIScope
@RequiredArgsConstructor
public class ModerationView extends VerticalLayout {

    private final transient FeedbackAccessService              feedbackAccessService;
    private final transient AccessEvaluator                    access;
    private final transient I18nService                        i18n;
    private final transient NotificationService                notificationService;
    private final transient ProviderProfileReadService         providerProfileReadService;
    private final transient ProviderProfileDisplayEnrichmentService enrichmentService;
    private final transient PaginationBar                      paginationBar;
    private final transient QueryStatusBar<ModerationQueueFilterDto> queryStatusBar;
    private final transient SettingsPaginationBinding           settingsPaginationBinding;

    private Div listContainer;
    private Span emptyStateLabel;
    @SuppressWarnings("java:S1450")
    private transient Consumer<Long> onOpenProviderProfile;

    @PostConstruct
    protected void init() {
        addClassName("moderation-view-layout");
        setTestId("moderation-view");
        setWidthFull();

        listContainer = new Div();
        listContainer.addClassName("moderation-list");

        emptyStateLabel = new Span(i18n.get(MODERATION_EMPTY));
        emptyStateLabel.addClassName("moderation-empty-label");
        emptyStateLabel.setVisible(false);

        VerticalLayout contentWrapper = new VerticalLayout(
                queryStatusBar, queryStatusBar.getQueryBlock(), listContainer, emptyStateLabel, paginationBar
        );
        contentWrapper.setPadding(false);
        contentWrapper.setSpacing(false);
        contentWrapper.setWidthFull();
        contentWrapper.addClassName("moderation-content-wrapper");
        add(contentWrapper);

        queryStatusBar.getQueryBlock().addEventListener(() -> {
            paginationBar.resetToFirstPage();
            refresh();
        });

        paginationBar.setPageChangeListener(_ -> refresh());
        settingsPaginationBinding.register(paginationBar, UserSettingsDto::getModerationPageSize, this::refresh);

        refresh();
    }

    @PreDestroy
    public void destroy() {
        settingsPaginationBinding.unregister();
    }

    /** Stores the callback that receives a provider-profile id when a card's profile link is clicked. */
    public void setOnOpenProviderProfile(Consumer<Long> onOpenProviderProfile) {
        this.onOpenProviderProfile = onOpenProviderProfile;
    }

    // Re-fetches the moderation queue with the current filter, sort and page.
    public void refreshOnTabSelect() {
        refresh();
    }

    private void refresh() {
        if (!access.canView()) {
            // fail closed -- this view is built for every session, but only a moderator may load the queue
            listContainer.removeAll();
            paginationBar.setTotalCount(0);
            return;
        }
        try {
            QueryBlock<ModerationQueueFilterDto> queryBlock = queryStatusBar.getQueryBlock();
            ModerationQueueFilterDto filter = queryBlock.getFilterProcessor().getOriginalFilter();
            Sort sort = queryBlock.getSortProcessor().getOriginalSort().getSort();
            FeedbackAccessService.ModerationQueuePage result =
                    feedbackAccessService.findModerationQueue(access.getCurrentUserId(), filter, sort, paginationBar.getCurrentPage(), paginationBar.getPageSize());
            listContainer.removeAll();
            if (!result.items().isEmpty()) {
                Map<Long, ProviderProfileDto> reportedProfiles = reportedProfilesOf(result.items());
                Map<Long, ProviderProfileDto> authorProfiles = providerProfileReadService.findByActorIds(
                        result.items().stream().map(ModerationQueueItemDto::getAuthorId).collect(Collectors.toSet()));
                result.items().forEach(item -> listContainer.add(buildCard(item, reportedProfiles, authorProfiles)));
            }
            emptyStateLabel.setVisible(result.items().isEmpty());
            paginationBar.setTotalCount(result.totalCount());
        } catch (Exception ex) {
            log.error("Failed to refresh moderation queue", ex);
            notificationService.failure(MODERATION_NOTIFICATION_LOAD_ERROR, ex);
            listContainer.removeAll();
            emptyStateLabel.setVisible(true);
            paginationBar.setTotalCount(0);
        } finally {
            queryStatusBar.update();
        }
    }

    // The reported profiles of a page, with the actor's name, read once for the whole page.
    private Map<Long, ProviderProfileDto> reportedProfilesOf(List<ModerationQueueItemDto> items) {
        Map<Long, ProviderProfileDto> found = providerProfileReadService.findByIds(
                items.stream().map(ModerationQueueItemDto::getEntityId).collect(Collectors.toSet()));
        if (found.isEmpty()) return Map.of();
        return enrichmentService.enrichWithActorInfo(List.copyOf(found.values())).stream()
                .collect(Collectors.toMap(ProviderProfileDto::getId, Function.identity()));
    }

    private Div buildCard(ModerationQueueItemDto item, Map<Long, ProviderProfileDto> reportedProfiles,
                          Map<Long, ProviderProfileDto> authorProfiles) {
        Div card = new Div();
        card.addClassName("feedback-entry");
        card.addClassName("moderation-card");
        card.setTestId("moderation-card");

        card.add(buildFieldRow(i18n.get(MODERATION_FIELD_REPORTED_PROFILE), buildReportedProfileValue(item, reportedProfiles)));
        card.add(buildFieldRow(i18n.get(MODERATION_FIELD_TYPE), new Span(item.getType().name())));
        card.add(buildFieldRow(i18n.get(MODERATION_FIELD_STATUS), new Span(item.getModerationStatus().name())));
        card.add(buildFieldRow(i18n.get(MODERATION_FIELD_CONTENT), buildContentValue(item)));
        card.add(buildFieldRow(i18n.get(MODERATION_FIELD_AUTHOR), buildAuthorValue(item, authorProfiles)));
        card.add(buildFieldRow(i18n.get(MODERATION_FIELD_REASON), new Span(item.getModerationReason())));
        card.add(buildFieldRow(i18n.get(MODERATION_FIELD_REPORTED), new Span(TimeZoneUtil.formatInstantHuman(item.getCreatedAt()))));
        card.add(buildActionRow(item));
        return card;
    }

    private Div buildFieldRow(String label, Component value) {
        Div row = new Div();
        row.addClassName("moderation-field-row");
        Span labelSpan = new Span(label + ":");
        labelSpan.addClassName("moderation-field-label");
        row.add(labelSpan, value);
        return row;
    }

    private Div buildContentValue(ModerationQueueItemDto item) {
        Div value = new Div();
        if (item.getType() == ModerationQueueItemType.FEEDBACK && item.getRating() != null) {
            value.add(new Span("★".repeat(item.getRating())));
        }
        Div text = new Div();
        text.getElement().setProperty("innerHTML", item.getContentText());
        value.add(text);
        return value;
    }

    private Component buildReportedProfileValue(ModerationQueueItemDto item, Map<Long, ProviderProfileDto> reportedProfiles) {
        return Optional.ofNullable(reportedProfiles.get(item.getEntityId()))
                .<Component>map(profile -> buildProfileLink(profile.getId(), profile.getActorName()))
                .orElseGet(() -> new Span("—"));
    }

    private Component buildAuthorValue(ModerationQueueItemDto item, Map<Long, ProviderProfileDto> authorProfiles) {
        return Optional.ofNullable(authorProfiles.get(item.getAuthorId()))
                .<Component>map(profile -> buildProfileLink(profile.getId(), item.getAuthorName()))
                .orElseGet(() -> new Span(Optional.ofNullable(item.getAuthorName())
                        .orElseGet(() -> i18n.get(FEEDBACK_AUTHOR_UNKNOWN))));
    }

    private UiTertiaryButton buildProfileLink(Long providerProfileId, String label) {
        UiTertiaryButton link = new UiTertiaryButton(label, true);
        link.addClassName("moderation-profile-link");
        link.addClickListener(_ -> {
            if (onOpenProviderProfile != null) onOpenProviderProfile.accept(providerProfileId);
        });
        return link;
    }

    private Div buildActionRow(ModerationQueueItemDto item) {
        UiIconButton approveButton = new UiIconButton(i18n.get(MODERATION_BUTTON_APPROVE), VaadinIcon.CHECK.create());
        approveButton.addClassName("moderation-approve-icon");
        approveButton.addClickListener(_ -> approve(item));

        UiIconButton confirmButton = new UiIconButton(i18n.get(MODERATION_BUTTON_CONFIRM_VIOLATION), VaadinIcon.BAN.create());
        confirmButton.addClassName("moderation-confirm-violation-icon");
        confirmButton.addClickListener(_ -> confirmViolation(item));

        Div actions = item.getModerationStatus() == FeedbackModerationStatus.CONFIRMED_HIDDEN
                ? new Div(approveButton)
                : new Div(approveButton, confirmButton);
        actions.addClassName("moderation-actions");
        return actions;
    }

    private void approve(ModerationQueueItemDto item) {
        try {
            if (item.getType() == ModerationQueueItemType.FEEDBACK) {
                feedbackAccessService.approveFeedback(item.getId(), access.getCurrentUserId());
            } else {
                feedbackAccessService.approveComment(item.getId(), access.getCurrentUserId());
            }
            notificationService.success(MODERATION_NOTIFICATION_APPROVED);
            refresh();
        } catch (Exception ex) {
            log.error("Error approving moderation queue item id={} type={}", item.getId(), item.getType(), ex);
            notificationService.failure(MODERATION_NOTIFICATION_ERROR, ex);
        }
    }

    private void confirmViolation(ModerationQueueItemDto item) {
        try {
            if (item.getType() == ModerationQueueItemType.FEEDBACK) {
                feedbackAccessService.confirmFeedbackViolation(item.getId(), access.getCurrentUserId());
            } else {
                feedbackAccessService.confirmCommentViolation(item.getId(), access.getCurrentUserId());
            }
            notificationService.success(MODERATION_NOTIFICATION_CONFIRMED);
            refresh();
        } catch (Exception ex) {
            log.error("Error confirming moderation queue item id={} type={}", item.getId(), item.getType(), ex);
            notificationService.failure(MODERATION_NOTIFICATION_ERROR, ex);
        }
    }
}
