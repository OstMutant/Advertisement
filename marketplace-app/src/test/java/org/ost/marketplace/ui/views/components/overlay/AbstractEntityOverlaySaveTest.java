package org.ost.marketplace.ui.views.components.overlay;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.ost.marketplace.services.i18n.I18nKey;
import org.ost.marketplace.ui.views.services.NotificationService;
import org.ost.platform.core.StaleWriteException;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoMoreInteractions;
import static org.mockito.Mockito.when;

/** A failed save is logged with its cause, shows only a translated message and leaves the form unsaved. */
@ExtendWith({MockitoExtension.class, OutputCaptureExtension.class})
class AbstractEntityOverlaySaveTest {

    private static final AbstractEntityOverlay.SaveConfig KEYS = new AbstractEntityOverlay.SaveConfig(
            I18nKey.SETTINGS_SAVED_SUCCESS, I18nKey.SETTINGS_NOTIFICATION_VALIDATION_FAILED,
            I18nKey.SETTINGS_NOTIFICATION_SAVE_ERROR, I18nKey.SETTINGS_NOTIFICATION_CONFLICT);

    @Mock private EntityOverlaySupport support;
    @Mock private NotificationService notificationService;
    @Mock private AbstractFormOverlayModeHandler<?> formHandler;

    private AbstractEntityOverlay<AbstractFormOverlayModeHandler<?>> overlayFailingWith(RuntimeException failure) {
        when(support.getNotification()).thenReturn(notificationService);
        when(formHandler.save()).thenThrow(failure);
        AbstractEntityOverlay<AbstractFormOverlayModeHandler<?>> overlay = new AbstractEntityOverlay<>() {
            @Override protected EntityOverlaySupport getSupport()            { return support; }
            @Override protected String               getOverlayCssClass()    { return "test-overlay"; }
            @Override protected I18nKey              getBreadcrumbLabelKey() { return I18nKey.SETTINGS_SAVED_SUCCESS; }
            @Override protected void                 switchTo()              { }
            @Override protected SaveConfig           saveConfig()            { return KEYS; }
            @Override protected void                 proceed()               { }
            @Override protected void                 afterDiscard()          { }
        };
        overlay.currentFormHandler = formHandler;
        return overlay;
    }

    @Test
    void unexpectedFailure_isLoggedAndReportedAsTheSaveError(CapturedOutput output) {
        IllegalStateException failure = new IllegalStateException("Could not open JDBC Connection");

        overlayFailingWith(failure).handleSave();

        verify(notificationService).failure(KEYS.saveError(), failure);
        verifyNoMoreInteractions(notificationService);
        verify(formHandler).afterSave(false);
        assertThat(output).contains("Save failed on").contains("Could not open JDBC Connection");
    }

    @Test
    void staleWrite_showsTheConflictMessage() {
        overlayFailingWith(new StaleWriteException("stale")).handleSave();

        verify(notificationService).error(KEYS.conflict());
        verifyNoMoreInteractions(notificationService);
    }
}
