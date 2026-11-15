package org.ost.orchestrator.spi;

import lombok.NonNull;
import org.ost.platform.advertisement.model.AdKind;

/**
 * Supplies UI-shell translations and markup to the audit-facing services: the deleted-actor suffix, AdKind labels,
 * deleted-taxon marking and the no-media placeholder. Implemented by marketplace-app's UiLabelHookImpl over I18nService.
 */
public interface UiLabelHook {
    String translateActorDeletedSuffix(@NonNull String actorName);

    String labelFor(@NonNull AdKind kind);

    String markDeleted(@NonNull String name);

    String noMediaPlaceholder();
}
