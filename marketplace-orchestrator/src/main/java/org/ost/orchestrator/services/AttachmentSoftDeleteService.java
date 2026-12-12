package org.ost.orchestrator.services;

import lombok.NonNull;
import lombok.RequiredArgsConstructor;
import org.ost.platform.attachment.spi.AttachmentPort;
import org.ost.platform.core.ComponentFactory;
import org.ost.platform.core.model.EntityRef;
import org.springframework.stereotype.Service;

import java.time.Instant;

/** Shared {@link AttachmentPort#softDeleteAll} write and its undo {@link AttachmentPort#restoreDeletedAt} for any domain's delete and restore paths. */
@Service
@RequiredArgsConstructor
public class AttachmentSoftDeleteService {

    private final ComponentFactory<AttachmentPort> attachmentPortFactory;

    public void softDeleteAll(@NonNull EntityRef entity, @NonNull Long actorId) {
        attachmentPortFactory.ifAvailable(p -> p.softDeleteAll(entity, actorId));
    }

    public void restoreDeletedAt(@NonNull EntityRef entity, @NonNull Instant deletedAt) {
        attachmentPortFactory.ifAvailable(p -> p.restoreDeletedAt(entity, deletedAt));
    }
}
