package org.ost.marketplace.ui.views.components.audit;

import com.vaadin.flow.component.html.ListItem;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;
import org.ost.marketplace.services.i18n.I18nKey;
import org.ost.marketplace.services.i18n.I18nService;
import org.ost.marketplace.services.i18n.InstantFormatter;
import org.ost.orchestrator.services.AuditQueryService;
import org.ost.platform.audit.api.AuditableSnapshot;
import org.ost.platform.audit.dto.AuditTimelineItemDto;
import org.ost.platform.core.model.ActionType;
import org.ost.platform.core.model.EntityRef;
import org.ost.platform.core.model.EntityType;
import org.ost.platform.feedback.dto.FeedbackCommentSnapshotDto;
import org.ost.platform.feedback.dto.FeedbackSnapshotDto;
import org.ost.platform.feedback.model.FeedbackModerationStatus;

import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Stream;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Named.named;
import static org.ost.marketplace.ui.support.ElementTree.withClass;
import static org.junit.jupiter.params.provider.Arguments.arguments;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/** A review or reply row is drawn as deleted only when it is really gone, has its own type style and labelled moderation fields. */
class AuditTimelineRowRendererFeedbackTest {

    private static final long ENTITY_ID = 42L;

    private AuditTimelineRowRenderer renderer;

    @BeforeEach
    void setUp() {
        I18nService i18n = mock(I18nService.class);
        when(i18n.get(any(I18nKey.class))).thenAnswer(inv -> inv.<I18nKey>getArgument(0).name());
        InstantFormatter formatter = mock(InstantFormatter.class);
        when(formatter.formatInstantHuman(any())).thenReturn("now");
        renderer = new AuditTimelineRowRenderer(i18n, formatter, new AuditChangeFormatter(i18n), mock(AuditQueryService.class));
    }

    private static AuditTimelineItemDto<AuditableSnapshot> item(EntityType type, AuditableSnapshot snapshot) {
        return new AuditTimelineItemDto<>(1L, new EntityRef(type, ENTITY_ID), ActionType.UPDATED, Instant.parse("2026-01-01T00:00:00Z"),
                List.of(), 7L, snapshot, null);
    }

    static Stream<Arguments> feedbackTypes() {
        return Stream.of(
                arguments(named("review", EntityType.FEEDBACK), new FeedbackSnapshotDto(FeedbackModerationStatus.HIDDEN, "spam")),
                arguments(named("reply", EntityType.FEEDBACK_COMMENT), new FeedbackCommentSnapshotDto(FeedbackModerationStatus.HIDDEN, "spam")));
    }

    @ParameterizedTest
    @MethodSource("feedbackTypes")
    void buildRow_existingEntry_isNotMarkedDeletedAndHasItsTypeStyle(EntityType type, AuditableSnapshot snapshot) {
        ListItem row = renderer.buildRow(item(type, snapshot),
                new AuditTimelineRowRenderer.RowContext(Map.of(), Set.of(new EntityRef(type, ENTITY_ID)), Set.of(), _ -> {}));

        assertThat(row.getClassNames()).doesNotContain("activity-feed-row--deleted");
        assertThat(withClass(row.getElement(), "activity-feed-type--" + type.name().toLowerCase())).isNotEmpty();
    }

    @ParameterizedTest
    @MethodSource("feedbackTypes")
    void buildRow_removedEntry_isMarkedDeleted(EntityType type, AuditableSnapshot snapshot) {
        ListItem row = renderer.buildRow(item(type, snapshot), new AuditTimelineRowRenderer.RowContext(Map.of(), Set.of(), Set.of(), _ -> {}));

        assertThat(row.getClassNames()).contains("activity-feed-row--deleted");
    }

    @ParameterizedTest
    @MethodSource("feedbackTypes")
    void buildRow_moderationFields_areShownWithTheirLabels(EntityType type, AuditableSnapshot snapshot) {
        ListItem row = renderer.buildRow(item(type, snapshot),
                new AuditTimelineRowRenderer.RowContext(Map.of(), Set.of(new EntityRef(type, ENTITY_ID)), Set.of(), _ -> {}));

        String text = row.getElement().getTextRecursively();
        assertThat(text).contains(I18nKey.CHANGES_FIELD_MODERATION_STATUS.name(), I18nKey.CHANGES_FIELD_MODERATION_REASON.name());
    }

    @Test
    void buildRow_deletedAdvertisementInTheRestorableSet_showsTheRestoreButton() {
        ListItem row = renderer.buildRow(deletedAdvertisement(),
                new AuditTimelineRowRenderer.RowContext(Map.of(), Set.of(), Set.of(1L), _ -> {}));

        assertThat(withClass(row.getElement(), "activity-feed-restore-btn")).hasSize(1);
    }

    @Test
    void buildRow_deletedAdvertisementNotInTheRestorableSet_showsNoRestoreButton() {
        ListItem row = renderer.buildRow(deletedAdvertisement(),
                new AuditTimelineRowRenderer.RowContext(Map.of(), Set.of(), Set.of(), _ -> {}));

        assertThat(withClass(row.getElement(), "activity-feed-restore-btn")).isEmpty();
    }

    private static AuditTimelineItemDto<AuditableSnapshot> deletedAdvertisement() {
        return new AuditTimelineItemDto<>(1L, new EntityRef(EntityType.ADVERTISEMENT, ENTITY_ID), ActionType.DELETED,
                Instant.parse("2026-01-01T00:00:00Z"), List.of(), 7L, null, null);
    }

}
