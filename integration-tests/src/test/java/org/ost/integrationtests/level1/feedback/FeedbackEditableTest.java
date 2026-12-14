package org.ost.integrationtests.level1.feedback;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.ost.platform.core.model.EntityType;
import org.ost.platform.feedback.dto.FeedbackCommentDto;
import org.ost.platform.feedback.dto.FeedbackDto;
import org.ost.platform.feedback.model.FeedbackModerationStatus;

import java.time.Instant;
import java.time.temporal.ChronoUnit;

import static org.assertj.core.api.Assertions.assertThat;

/** Plain unit test (no Spring context, no DB) — an entry is editable only while it is inside the edit window and not hidden by moderation. */
class FeedbackEditableTest {

    private static FeedbackDto feedback(FeedbackModerationStatus status, Instant createdAt) {
        return new FeedbackDto(1L, EntityType.PROVIDER_PROFILE, 2L, 3L, 5, "text", status, null, createdAt, null, 1L);
    }

    private static FeedbackCommentDto comment(FeedbackModerationStatus status, Instant createdAt) {
        return new FeedbackCommentDto(1L, 2L, 3L, "text", status, null, createdAt, null, 1L);
    }

    @Test
    void isEditable_visibleAndInsideTheWindow_isTrue() {
        Instant now = Instant.now();

        assertThat(feedback(FeedbackModerationStatus.NEW, now).isEditable()).isTrue();
        assertThat(comment(FeedbackModerationStatus.NEW, now).isEditable()).isTrue();
    }

    @ParameterizedTest
    @EnumSource(value = FeedbackModerationStatus.class, names = {"HIDDEN", "CONFIRMED_HIDDEN"})
    void isEditable_hidden_isFalseEvenInsideTheWindow(FeedbackModerationStatus hidden) {
        Instant now = Instant.now();

        assertThat(feedback(hidden, now).isEditable()).isFalse();
        assertThat(comment(hidden, now).isEditable()).isFalse();
    }

    @Test
    void isEditable_visibleButPastTheWindow_isFalse() {
        Instant old = Instant.now().minus(49, ChronoUnit.HOURS);

        assertThat(feedback(FeedbackModerationStatus.NEW, old).isEditable()).isFalse();
        assertThat(comment(FeedbackModerationStatus.NEW, old).isEditable()).isFalse();
    }
}
