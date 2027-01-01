package org.ost.marketplace.ui.views.components;

import com.vaadin.flow.component.html.Div;
import com.vaadin.flow.component.html.Span;
import com.vaadin.flow.component.icon.VaadinIcon;
import com.vaadin.flow.spring.annotation.SpringComponent;
import jakarta.annotation.PostConstruct;
import lombok.Getter;
import lombok.NonNull;
import lombok.RequiredArgsConstructor;
import lombok.Value;
import org.ost.marketplace.services.i18n.I18nService;
import org.ost.marketplace.services.security.AccessEvaluator;
import org.ost.marketplace.ui.core.Configurable;
import org.ost.marketplace.ui.core.Initialization;
import org.ost.marketplace.ui.core.UiComponentFactory;
import org.ost.marketplace.ui.views.components.buttons.UiIconButton;
import org.ost.marketplace.ui.views.components.buttons.UiPrimaryButton;
import org.ost.marketplace.ui.views.components.dialogs.ReportReasonDialog;
import org.ost.marketplace.ui.views.components.fields.StarRatingField;
import org.ost.marketplace.ui.views.components.fields.UiTextArea;
import org.ost.marketplace.ui.views.rules.I18nParams;
import org.ost.marketplace.ui.views.services.NotificationService;
import org.ost.marketplace.ui.views.services.pagination.SettingsPaginationBinding;
import org.ost.marketplace.ui.views.utils.HtmlExcerptUtil;
import org.ost.orchestrator.services.FeedbackAccessService;
import org.ost.orchestrator.services.FeedbackWriteService;
import org.ost.platform.core.model.EntityRef;
import org.ost.platform.feedback.dto.FeedbackAggregateDto;
import org.ost.platform.feedback.dto.FeedbackCommentDto;
import org.ost.platform.feedback.dto.FeedbackDto;
import org.ost.platform.feedback.dto.FeedbackSaveDto;
import org.ost.platform.feedback.model.FeedbackModerationStatus;
import org.ost.platform.user.dto.UserSettingsDto;
import org.springframework.context.annotation.Scope;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;

import static org.ost.marketplace.services.i18n.I18nKey.FEEDBACK_AGGREGATE_COUNT;
import static org.ost.marketplace.services.i18n.I18nKey.FEEDBACK_AGGREGATE_COUNT_TITLE;
import static org.ost.marketplace.services.i18n.I18nKey.FEEDBACK_AUTHOR_UNKNOWN;
import static org.ost.marketplace.services.i18n.I18nKey.FEEDBACK_BUTTON_REPORT;
import static org.ost.marketplace.services.i18n.I18nKey.FEEDBACK_CENSORED_TEXT;
import static org.ost.marketplace.services.i18n.I18nKey.FEEDBACK_CONFIRM_REPORT_BUTTON;
import static org.ost.marketplace.services.i18n.I18nKey.FEEDBACK_CONFIRM_REPORT_CANCEL_BUTTON;
import static org.ost.marketplace.services.i18n.I18nKey.FEEDBACK_CONFIRM_REPORT_TITLE;
import static org.ost.marketplace.services.i18n.I18nKey.FEEDBACK_EMPTY;
import static org.ost.marketplace.services.i18n.I18nKey.FEEDBACK_FORM_BUTTON_ADD;
import static org.ost.marketplace.services.i18n.I18nKey.FEEDBACK_FORM_BUTTON_CLOSE;
import static org.ost.marketplace.services.i18n.I18nKey.FEEDBACK_FORM_BUTTON_DISCARD;
import static org.ost.marketplace.services.i18n.I18nKey.FEEDBACK_FORM_BUTTON_EDIT;
import static org.ost.marketplace.services.i18n.I18nKey.FEEDBACK_FORM_BUTTON_SUBMIT;
import static org.ost.marketplace.services.i18n.I18nKey.FEEDBACK_FORM_FIELD_RATING;
import static org.ost.marketplace.services.i18n.I18nKey.FEEDBACK_FORM_FIELD_TEXT;
import static org.ost.marketplace.services.i18n.I18nKey.FEEDBACK_FORM_RATING_STAR;
import static org.ost.marketplace.services.i18n.I18nKey.FEEDBACK_NOTIFICATION_REPORTED;
import static org.ost.marketplace.services.i18n.I18nKey.FEEDBACK_NOTIFICATION_SAVED;
import static org.ost.marketplace.services.i18n.I18nKey.FEEDBACK_REPORT_REASON_LABEL;
import static org.ost.marketplace.services.i18n.I18nKey.FEEDBACK_SECTION_LABEL;

/** Rating and text feedback list with submission form, hidden when feedback starter is absent. */
@SpringComponent
@Scope("prototype")
@RequiredArgsConstructor
public class FeedbackPanel extends Div
        implements Configurable<FeedbackPanel, FeedbackPanel.Parameters>, Initialization<FeedbackPanel>, I18nParams {

    /** Feedback target and its owner's user id; the owner is not offered the add-feedback form for their own entity. */
    @Value
    @lombok.Builder
    public static class Parameters {
        @NonNull EntityRef entityRef;
        @NonNull Long       ownerUserId;
    }

    private final FeedbackAccessService     feedbackAccessService;
    private final FeedbackWriteService      feedbackWriteService;
    private final AccessEvaluator           access;
    private final NotificationService       notificationService;
    private final PaginationBar             paginationBar;
    private final SettingsPaginationBinding settingsPaginationBinding;
    private final UiComponentFactory<FeedbackReplyPanel, FeedbackReplyPanel.Parameters> feedbackReplyPanelFactory;
    @Getter
    private final I18nService               i18nService;

    private Div headerContainer;
    private Div listContainer;
    private boolean hasOwnEntry;
    private Div formContainer;
    private boolean addFormOpen = false;
    private Long ownerUserId;
    private final Map<Long, FeedbackReplyPanel> replyPanelsByFeedbackId = new HashMap<>();

    @Override
    @PostConstruct
    public FeedbackPanel init() {
        addClassName("feedback-panel");
        setTestId("feedback-panel");
        return this;
    }

    @Override
    public FeedbackPanel configure(Parameters p) {
        removeAll();
        boolean available = feedbackAccessService.isAvailable();
        setVisible(available);
        if (!available) return this;

        EntityRef entityRef = p.getEntityRef();
        ownerUserId = p.getOwnerUserId();
        paginationBar.resetToFirstPage();

        headerContainer = new Div();
        headerContainer.addClassName("feedback-header");
        add(headerContainer);
        buildFormContainer(entityRef);
        add(formContainer);
        listContainer = new Div();
        listContainer.addClassName("feedback-list");
        add(listContainer);
        add(paginationBar);

        paginationBar.setPageChangeListener(_ -> refreshList(entityRef));
        settingsPaginationBinding.register(paginationBar, UserSettingsDto::getFeedbackPageSize, () -> refreshList(entityRef));

        refresh(entityRef);
        return this;
    }

    private void buildFormContainer(EntityRef entityRef) {
        formContainer = new Div();
        formContainer.addClassName("feedback-form-container");
        if (addFormOpen && canAdd()) {
            formContainer.add(buildForm(entityRef));
        } else {
            formContainer.add(buildAddTrigger(entityRef));
        }
    }

    private Div buildAddTrigger(EntityRef entityRef) {
        Div trigger = new Div();
        trigger.addClassName("feedback-add-trigger");
        UiPrimaryButton triggerButton = new UiPrimaryButton(getValue(FEEDBACK_FORM_BUTTON_ADD), VaadinIcon.PLUS.create());
        triggerButton.addClassName("feedback-add-button");
        triggerButton.addClickListener(_ -> {
            addFormOpen = true;
            formContainer.removeAll();
            formContainer.add(buildForm(entityRef));
        });
        trigger.add(triggerButton);
        return trigger;
    }

    private boolean canAdd() {
        return access.isLoggedIn() && !hasOwnEntry && !access.getCurrentUserId().equals(ownerUserId);
    }

    private void updateAddControlsVisibility(EntityRef entityRef) {
        if (canAdd()) {
            if (!addFormOpen) {
                formContainer.removeAll();
                formContainer.add(buildAddTrigger(entityRef));
            }
        } else {
            formContainer.removeAll();
            addFormOpen = false;
        }
    }

    private void refresh(EntityRef entityRef) {
        refreshHeader(entityRef);
        refreshList(entityRef);
        updateAddControlsVisibility(entityRef);
    }

    private void refreshHeader(EntityRef entityRef) {
        headerContainer.removeAll();
        FeedbackAggregateDto aggregate = feedbackAccessService.getAggregate(entityRef.entityType(), entityRef.entityId());
        Span label = new Span(getValue(FEEDBACK_SECTION_LABEL));
        label.addClassName("feedback-header-label");
        headerContainer.add(label);
        paginationBar.setTotalCount(feedbackAccessService.count(entityRef.entityType(), entityRef.entityId()));
        if (aggregate.reviewCount() > 0) {
            int rounded = (int) Math.round(aggregate.avgRating());
            Span stars = new Span("★".repeat(rounded) + "☆".repeat(5 - rounded));
            stars.addClassName("feedback-header-stars");
            Span avg = new Span("%.1f".formatted(aggregate.avgRating()));
            avg.addClassName("feedback-header-avg");
            Span count = new Span(getValue(FEEDBACK_AGGREGATE_COUNT, aggregate.reviewCount()));
            count.addClassName("feedback-header-count");
            count.getElement().setAttribute("title", getValue(FEEDBACK_AGGREGATE_COUNT_TITLE, aggregate.reviewCount()));
            headerContainer.add(stars, avg, count);
        }
    }

    private void refreshList(EntityRef entityRef) {
        listContainer.removeAll();
        List<FeedbackDto> entries = feedbackAccessService.findForEntity(entityRef.entityType(), entityRef.entityId(),
                paginationBar.getCurrentPage(), paginationBar.getPageSize());
        hasOwnEntry = access.isLoggedIn()
                && feedbackAccessService.hasFeedbackBy(access.getCurrentUserId(), entityRef.entityType(), entityRef.entityId());
        if (entries.isEmpty()) {
            Span empty = new Span(getValue(FEEDBACK_EMPTY));
            empty.addClassName("feedback-empty");
            listContainer.add(empty);
            return;
        }
        Map<Long, String> authorNamesById = feedbackAccessService.resolveAuthorNames(
                entries.stream().map(FeedbackDto::authorId).collect(Collectors.toSet()));
        Set<Long> currentFeedbackIds = entries.stream().map(FeedbackDto::id).collect(Collectors.toSet());
        replyPanelsByFeedbackId.keySet().removeIf(id -> !currentFeedbackIds.contains(id));
        Map<Long, FeedbackCommentDto> repliesByFeedbackId = feedbackAccessService.findCommentsByFeedbackIds(currentFeedbackIds);

        entries.forEach(entry -> {
            FeedbackReplyPanel.Parameters replyParameters =
                    new FeedbackReplyPanel.Parameters(entry.id(), ownerUserId, repliesByFeedbackId.get(entry.id()));
            FeedbackReplyPanel replyPanel = replyPanelsByFeedbackId
                    .computeIfAbsent(entry.id(), _ -> feedbackReplyPanelFactory.get())
                    .configure(replyParameters);
            listContainer.add(buildEntryRow(entityRef, entry, authorNamesById));
            listContainer.add(replyPanel);
        });
    }

    private Div buildEntryRow(EntityRef entityRef, FeedbackDto entry, Map<Long, String> authorNamesById) {
        Div row = new Div();
        row.addClassName("feedback-entry");
        row.addClassName("feedback-entry-row");
        row.setTestId("feedback-entry");

        boolean editable = access.isLoggedIn()
                && entry.authorId().equals(access.getCurrentUserId())
                && entry.isEditable();

        Div contentColumn = new Div();
        contentColumn.addClassName("feedback-entry-content");

        Div viewContainer = new Div();
        Div editContainer = new Div();
        editContainer.addClassName("feedback-entry-edit");
        editContainer.setVisible(false);

        if (entry.moderationStatus().isHidden()) {
            Span censored = new Span(getValue(FEEDBACK_CENSORED_TEXT));
            censored.addClassName("feedback-entry-censored-text");
            viewContainer.add(censored);
        } else {
            Span stars = new Span("★".repeat(entry.rating()) + "☆".repeat(5 - entry.rating()));
            stars.addClassName("feedback-entry-rating");

            Div text = new Div();
            text.addClassName("feedback-entry-text");
            text.getElement().setProperty("innerHTML", entry.feedbackText());

            viewContainer.add(stars, text);
        }

        Div header = new Div();
        header.addClassName("feedback-entry-header");
        Span author = new Span(Optional.ofNullable(authorNamesById.get(entry.authorId()))
                .orElseGet(() -> getValue(FEEDBACK_AUTHOR_UNKNOWN)));
        author.addClassName("feedback-entry-author");
        header.add(author);

        Div viewActions = new Div();
        viewActions.addClassName("entity-actions-column");
        viewActions.setTestId("feedback-entry-actions");
        Div editActions = new Div();
        editActions.addClassName("entity-actions-column");
        editActions.setVisible(false);

        if (editable) {
            buildEditControls(entityRef, entry, viewContainer, editContainer, viewActions, editActions);
        }

        boolean canSeeReport = access.isLoggedIn() && !entry.authorId().equals(access.getCurrentUserId());
        boolean canReport = canSeeReport && entry.moderationStatus() == FeedbackModerationStatus.NEW;
        if (canSeeReport) {
            UiIconButton reportButton = new UiIconButton(getValue(FEEDBACK_BUTTON_REPORT), VaadinIcon.FLAG.create());
            reportButton.addClassName("feedback-report-icon");
            reportButton.setEnabled(canReport);
            reportButton.addClickListener(_ -> new ReportReasonDialog(
                    getValue(FEEDBACK_CONFIRM_REPORT_TITLE),
                    getValue(FEEDBACK_REPORT_REASON_LABEL),
                    getValue(FEEDBACK_CONFIRM_REPORT_BUTTON),
                    getValue(FEEDBACK_CONFIRM_REPORT_CANCEL_BUTTON),
                    reason -> FeedbackErrorHandlingUtil.runCatchingFeedbackErrors(notificationService, () -> {
                        feedbackAccessService.flagFeedback(entry.id(), access.getCurrentUserId(), reason);
                        notificationService.success(FEEDBACK_NOTIFICATION_REPORTED);
                        refresh(entityRef);
                    })
            ).open());
            viewActions.add(reportButton);
        }

        contentColumn.add(header, viewContainer, editContainer);
        row.add(contentColumn, viewActions, editActions);
        return row;
    }

    private void buildEditControls(EntityRef entityRef, FeedbackDto entry, Div viewContainer, Div editContainer, Div viewActions, Div editActions) {
        StarRatingField editRatingField = new StarRatingField(getValue(FEEDBACK_FORM_FIELD_RATING), n -> getValue(FEEDBACK_FORM_RATING_STAR, n));
        editRatingField.setValue(entry.rating());
        editRatingField.addClassName("feedback-entry-edit-rating");

        // the stored text is sanitized markup; the plain text field shows and compares its visible text
        String editableText = HtmlExcerptUtil.editableText(entry.feedbackText());
        UiTextArea editTextField = new UiTextArea(getValue(FEEDBACK_FORM_FIELD_TEXT), null,
                FeedbackSaveDto.TEXT_MAX_LENGTH, true, "feedback-entry-edit-field-text");
        editTextField.setValue(editableText);

        UiIconButton saveButton = new UiIconButton(getValue(FEEDBACK_FORM_BUTTON_SUBMIT), VaadinIcon.CHECK.create());
        saveButton.addClassName("feedback-entry-save-icon");
        saveButton.addClickListener(_ -> {
            boolean blankText = editTextField.flagIfBlank();
            if (editRatingField.getValue() == null || blankText) return;
            FeedbackErrorHandlingUtil.runCatchingFeedbackErrors(notificationService, () -> {
                feedbackWriteService.edit(access.getCurrentUserId(), entry.id(), editRatingField.getValue(), editTextField.getValue(), entry.version());
                notificationService.success(FEEDBACK_NOTIFICATION_SAVED);
                refresh(entityRef);
            });
        });

        UiIconButton discardButton = new UiIconButton(getValue(FEEDBACK_FORM_BUTTON_DISCARD), VaadinIcon.CLOSE_SMALL.create());
        discardButton.addClassName("feedback-entry-discard-icon");
        discardButton.addClickListener(_ -> {
            boolean unchanged = Objects.equals(editRatingField.getValue(), entry.rating())
                    && Objects.equals(editTextField.getValue(), editableText);
            if (unchanged) {
                viewContainer.setVisible(true);
                editContainer.setVisible(false);
                viewActions.setVisible(true);
                editActions.setVisible(false);
            } else {
                editRatingField.setValue(entry.rating());
                editTextField.setValue(editableText);
            }
        });

        Div editFields = new Div();
        editFields.addClassName("feedback-entry-edit-fields");
        editFields.add(editRatingField, editTextField);

        editActions.add(saveButton, discardButton);
        editContainer.add(editFields);

        UiIconButton editButton = new UiIconButton(getValue(FEEDBACK_FORM_BUTTON_EDIT), VaadinIcon.EDIT.create());
        editButton.addClassName("feedback-entry-edit-icon");
        editButton.addClickListener(_ -> {
            boolean opening = !editContainer.isVisible();
            if (opening) {
                viewContainer.setVisible(false);
                editContainer.setVisible(true);
                viewActions.setVisible(false);
                editActions.setVisible(true);
            } else {
                editRatingField.setValue(entry.rating());
                editTextField.setValue(editableText);
                viewContainer.setVisible(true);
                editContainer.setVisible(false);
                viewActions.setVisible(true);
                editActions.setVisible(false);
            }
        });
        viewActions.add(editButton);
    }

    private Div buildForm(EntityRef entityRef) {
        Div form = new Div();
        form.addClassName("feedback-form");

        Span ratingLabel = new Span(getValue(FEEDBACK_FORM_FIELD_RATING));
        ratingLabel.addClassName("feedback-form-rating-label");

        StarRatingField ratingField = new StarRatingField(getValue(FEEDBACK_FORM_FIELD_RATING), n -> getValue(FEEDBACK_FORM_RATING_STAR, n));
        ratingField.setValue(5);
        ratingField.addClassName("feedback-form-rating");

        UiTextArea textField = new UiTextArea(getValue(FEEDBACK_FORM_FIELD_TEXT), null, FeedbackSaveDto.TEXT_MAX_LENGTH, true, "feedback-form-field-text");

        UiIconButton submit = new UiIconButton(getValue(FEEDBACK_FORM_BUTTON_SUBMIT), VaadinIcon.CHECK.create());
        submit.addClassName("feedback-form-submit");
        submit.addClickListener(_ -> {
            boolean blankText = textField.flagIfBlank();
            if (ratingField.getValue() == null || blankText) return;
            FeedbackErrorHandlingUtil.runCatchingFeedbackErrors(notificationService, () -> {
                feedbackWriteService.create(access.getCurrentUserId(), entityRef.entityId(), ratingField.getValue(), textField.getValue());
                notificationService.success(FEEDBACK_NOTIFICATION_SAVED);
                addFormOpen = false;
                refresh(entityRef);
            });
        });

        UiIconButton close = new UiIconButton(getValue(FEEDBACK_FORM_BUTTON_CLOSE), VaadinIcon.CLOSE.create());
        close.addClassName("feedback-form-close");
        close.addClickListener(_ -> {
            addFormOpen = false;
            formContainer.removeAll();
            formContainer.add(buildAddTrigger(entityRef));
        });

        Div fields = new Div();
        fields.addClassName("feedback-form-fields");
        fields.add(ratingLabel, ratingField, textField);

        Div actions = new Div();
        actions.addClassName("feedback-form-actions");
        actions.add(submit, close);

        form.add(fields, actions);
        return form;
    }
}
