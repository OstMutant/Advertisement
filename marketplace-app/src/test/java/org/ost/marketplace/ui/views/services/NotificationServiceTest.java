package org.ost.marketplace.ui.views.services;

import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;
import org.ost.marketplace.services.i18n.I18nKey;
import org.ost.marketplace.services.i18n.I18nService;
import org.ost.orchestrator.exception.AccessDeniedException;
import org.ost.platform.core.LastAdministratorException;
import org.ost.platform.core.StaleWriteException;
import org.ost.platform.core.TooManyAttemptsException;
import org.ost.platform.feedback.model.FeedbackNotModeratableException;
import org.ost.platform.taxon.model.TaxonDeletedException;
import org.ost.platform.taxon.model.TaxonNotDeletedException;

import java.util.stream.Stream;

import static org.junit.jupiter.params.provider.Arguments.arguments;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doNothing;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.spy;
import static org.mockito.Mockito.verify;

/** A failure shows the translated reason of a known refusal and otherwise the fallback, never the exception's own text. */
class NotificationServiceTest {

    static Stream<Arguments> failures() {
        return Stream.of(
                arguments(new AccessDeniedException("denied id=5"), I18nKey.COMMON_NOTIFICATION_ACCESS_DENIED),
                arguments(new StaleWriteException("Taxon 5 was modified"), I18nKey.COMMON_NOTIFICATION_STALE_WRITE),
                arguments(new LastAdministratorException("Account 1 is the last"), I18nKey.COMMON_NOTIFICATION_LAST_ADMINISTRATOR),
                arguments(new TaxonDeletedException("Taxon 5 is deleted"), I18nKey.COMMON_NOTIFICATION_TAXON_DELETED),
                arguments(new TaxonNotDeletedException("Taxon 5 is not deleted"), I18nKey.COMMON_NOTIFICATION_TAXON_NOT_DELETED),
                arguments(new FeedbackNotModeratableException("Comment 5"), I18nKey.COMMON_NOTIFICATION_NOT_AWAITING_MODERATION),
                arguments(new TooManyAttemptsException("Too many feedback entries"), I18nKey.COMMON_NOTIFICATION_TOO_MANY_ATTEMPTS),
                arguments(new IllegalStateException("Could not open JDBC Connection"), I18nKey.REFERENCE_DATA_LOAD_ERROR));
    }

    @ParameterizedTest
    @MethodSource("failures")
    void failure_showsOnlyATranslatedMessage(Exception exception, I18nKey expected) {
        NotificationService service = spy(new NotificationService(mock(I18nService.class)));
        doNothing().when(service).error(any());

        service.failure(I18nKey.REFERENCE_DATA_LOAD_ERROR, exception);

        verify(service).error(expected);
    }
}
