package org.ost.marketplace.ui.views.components.overlay;

import lombok.NonNull;
import jakarta.validation.ConstraintViolationException;
import com.vaadin.flow.component.Component;
import lombok.extern.slf4j.Slf4j;
import org.ost.marketplace.services.i18n.I18nKey;
import org.ost.marketplace.services.i18n.I18nService;
import org.ost.marketplace.ui.views.services.NotificationService;
import org.ost.orchestrator.services.AccessDeniedException;
import org.ost.platform.core.StaleWriteException;

import java.util.ArrayList;
import java.util.List;

import static org.ost.marketplace.services.i18n.I18nKey.OVERLAY_BREADCRUMB_VIEW;
import static org.ost.marketplace.services.i18n.I18nKey.OVERLAY_POST_SAVE_REFRESH_FAILED;

/** Base for entity overlays: owns the layout, the current form handler and the breadcrumb chain. */
@Slf4j
@SuppressWarnings("java:S110")
public abstract class AbstractEntityOverlay<H extends AbstractFormOverlayModeHandler<?>> extends BaseOverlay {

    /** Notification keys for each save outcome. */
    public record SaveConfig(@NonNull I18nKey success, @NonNull I18nKey validFailed,
                             @NonNull I18nKey saveError, @NonNull I18nKey conflict) {}

    protected OverlayLayout layout;
    protected H             currentFormHandler;

    protected abstract EntityOverlaySupport getSupport();
    protected abstract String               getOverlayCssClass();
    protected abstract I18nKey              getBreadcrumbLabelKey();
    protected abstract void                 switchTo();
    protected abstract SaveConfig           saveConfig();
    protected abstract void                 proceed();
    protected abstract void                 afterDiscard();

    protected I18nService         i18n()        { return getSupport().getI18n(); }
    protected NotificationService notification() { return getSupport().getNotification(); }

    protected final boolean hasUnsavedChanges() {
        return currentFormHandler != null && currentFormHandler.hasChanges();
    }

    /** Warns and shows the refresh-failed notification, then runs {@code onMissing}, for a post-save refetch that raced a concurrent delete. */
    protected final void onPostSaveRefetchMissing(Runnable onMissing) {
        log.warn("Post-save refetch returned empty on {}", getClass().getSimpleName());
        notification().error(OVERLAY_POST_SAVE_REFRESH_FAILED);
        onMissing.run();
    }

    // Overridden by overlays with a View mode; overlays without one keep the false defaults.
    protected boolean isEditMode()      { return false; }
    protected boolean enteredFromView() { return false; }

    protected List<BreadcrumbStep> buildBreadcrumbSteps() {
        List<BreadcrumbStep> steps = new ArrayList<>();
        steps.add(new BreadcrumbStep(i18n().get(getBreadcrumbLabelKey()), this::closeToList));
        if (isEditMode() && enteredFromView()) {
            steps.add(new BreadcrumbStep(i18n().get(OVERLAY_BREADCRUMB_VIEW), this::handleCancel));
        }
        return steps;
    }

    // Reuses an already-computed steps list, avoiding a duplicate buildBreadcrumbSteps() call.
    protected List<Component> buildBreadcrumbLinks(List<BreadcrumbStep> steps) {
        return steps.stream()
                .<Component>map(step -> getSupport().createBreadcrumbButton(step.label(), step.onClick()))
                .toList();
    }

    protected final void handleSave() {
        try {
            if (currentFormHandler.save()) {
                notification().success(saveConfig().success());
                currentFormHandler.afterSave(true);
                proceed();
            } else {
                notification().error(saveConfig().validFailed());
                currentFormHandler.afterSave(false);
            }
        } catch (AccessDeniedException e) {
            log.warn("Access denied on save: {}", e.getMessage());
            notification().accessDenied();
            currentFormHandler.afterSave(false);
        } catch (StaleWriteException e) {
            log.warn("Stale write on save: {}", e.getMessage());
            notification().error(saveConfig().conflict());
            currentFormHandler.afterSave(false);
        } catch (ConstraintViolationException e) {
            log.warn("Validation error on save: {}", e.getMessage());
            notification().validationFailed(saveConfig().validFailed(), e);
            currentFormHandler.afterSave(false);
        } catch (Exception e) {
            log.error("Save failed on {}", getClass().getSimpleName(), e);
            notification().failure(saveConfig().saveError(), e);
            currentFormHandler.afterSave(false);
        }
    }

    protected final void doCancel() {
        if (currentFormHandler != null) currentFormHandler.discardChanges();
        afterDiscard();
    }

    @Override
    protected void buildContent() {
        addClassName(getOverlayCssClass());
    }

    @Override
    protected void onEsc() {
        handleCancel();
    }

    protected void launchSession(Runnable doSwitch) {
        if (layout != null) layout.removeFromParent();
        layout = getSupport().createLayout(List.<Component>of());
        doSwitch.run();
        add(layout);
        open();
    }

    protected void handleCancel() {
        getSupport().handleCancel(hasUnsavedChanges(), this::doCancel);
    }
}
