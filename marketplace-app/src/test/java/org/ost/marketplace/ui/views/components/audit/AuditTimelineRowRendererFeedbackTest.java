package org.ost.marketplace.ui.views.components.audit;

import com.vaadin.flow.component.html.Div;
import com.vaadin.flow.dom.Element;
import org.junit.jupiter.api.BeforeEach;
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
        Div row = renderer.buildRow(item(type, snapshot),
                new AuditTimelineRowRenderer.RowContext(Map.of(), Set.of(new EntityRef(type, ENTITY_ID))));

        assertThat(row.getClassNames()).doesNotContain("activity-feed-row--deleted");
        assertThat(texts(row, "activity-feed-type--" + type.name().toLowerCase())).isNotEmpty();
    }

    @ParameterizedTest
    @MethodSource("feedbackTypes")
    void buildRow_removedEntry_isMarkedDeleted(EntityType type, AuditableSnapshot snapshot) {
        Div row = renderer.buildRow(item(type, snapshot), new AuditTimelineRowRenderer.RowContext(Map.of(), Set.of()));

        assertThat(row.getClassNames()).contains("activity-feed-row--deleted");
    }

    @ParameterizedTest
    @MethodSource("feedbackTypes")
    void buildRow_moderationFields_areShownWithTheirLabels(EntityType type, AuditableSnapshot snapshot) {
        Div row = renderer.buildRow(item(type, snapshot),
                new AuditTimelineRowRenderer.RowContext(Map.of(), Set.of(new EntityRef(type, ENTITY_ID))));

        String text = row.getElement().getTextRecursively();
        assertThat(text).contains(I18nKey.CHANGES_FIELD_MODERATION_STATUS.name(), I18nKey.CHANGES_FIELD_MODERATION_REASON.name());
    }

    private static List<Element> texts(Div row, String cssClass) {
        return descendants(row.getElement()).filter(e -> !e.isTextNode() && e.getClassList().contains(cssClass)).toList();
    }

    private static Stream<Element> descendants(Element element) {
        return Stream.concat(Stream.of(element), element.getChildren().flatMap(AuditTimelineRowRendererFeedbackTest::descendants));
    }
}
