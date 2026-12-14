package org.ost.orchestrator.spi;

import lombok.NonNull;
import org.ost.platform.advertisement.model.AdKind;

/** Supplies UI-shell translations (the deleted-actor suffix, AdKind labels and the no-media placeholder) to the audit-facing services. */
public interface UiLabelHook {
    String translateActorDeletedSuffix(@NonNull String actorName);

    String labelFor(@NonNull AdKind kind);

    String noMediaPlaceholder();
}
