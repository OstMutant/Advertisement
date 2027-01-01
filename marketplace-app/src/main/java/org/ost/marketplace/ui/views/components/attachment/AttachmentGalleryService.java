package org.ost.marketplace.ui.views.components.attachment;

import com.vaadin.flow.component.Component;
import com.vaadin.flow.spring.annotation.SpringComponent;
import lombok.NonNull;
import lombok.RequiredArgsConstructor;
import org.ost.platform.core.ComponentFactory;
import org.ost.orchestrator.services.AttachmentMediaService;
import org.ost.platform.attachment.dto.AttachmentItemDto;
import org.ost.platform.core.model.EntityRef;
import org.ost.platform.core.model.EntityType;

import java.util.List;

/** Builds attachment galleries for view, create and edit modes, and opens the media viewer for an entity. */
@SpringComponent
@RequiredArgsConstructor
public class AttachmentGalleryService {

    private final ComponentFactory<AttachmentGallery> galleryFactory;
    private final ComponentFactory<MediaViewer>       mediaViewerFactory;
    private final AttachmentMediaService               attachmentMediaService;

    public Component buildGalleryForView(@NonNull EntityRef entity) {
        AttachmentGallery gallery = galleryFactory.get();
        gallery.configureForView(entity.entityType(), entity.entityId());
        return gallery;
    }

    public FormHandle buildGalleryForCreate(@NonNull EntityType entityType, @NonNull String tempSessionId) {
        AttachmentGallery gallery = galleryFactory.get();
        gallery.configureForCreate(entityType, tempSessionId);
        return new Handle(gallery);
    }

    public FormHandle buildGalleryForEdit(@NonNull EntityRef entity) {
        AttachmentGallery gallery = galleryFactory.get();
        gallery.configureForEdit(entity.entityType(), entity.entityId());
        return new Handle(gallery);
    }

    public void openMediaViewer(@NonNull EntityRef entity) {
        List<AttachmentItemDto> attachments =
                attachmentMediaService.getByEntityId(entity.entityType(), entity.entityId());
        if (!attachments.isEmpty()) {
            mediaViewerFactory.get().open(attachments, 0);
        }
    }

    /** Form-facing gallery facade: commit() attaches pending temp uploads to an entity and completeCommit() forgets them once the save succeeded, discard() drops them, hasChanges() tells whether any are pending, loadFromSnapshotId() restores a snapshot. */
    public interface FormHandle {
        Component getComponent();
        Long commit(@NonNull EntityRef entity);
        void completeCommit(@NonNull Long entityId);
        boolean hasChanges();
        void discard();
        void setOnChangedListener(@NonNull Runnable onChanged);
        void loadFromSnapshotId(Long snapshotId);
    }

    /** Delegates every FormHandle call straight to the wrapped AttachmentGallery. */
    private record Handle(AttachmentGallery gallery) implements FormHandle {
        @Override public Component getComponent() { return gallery; }
        @Override public Long commit(@NonNull EntityRef entity) {
            return gallery.commitTempUploads(entity.entityType(), entity.entityId());
        }
        @Override public void completeCommit(@NonNull Long entityId) { gallery.completeCommit(entityId); }
        @Override public boolean hasChanges() { return gallery.hasPendingChanges(); }
        @Override public void discard() { gallery.discardTempUploads(); }
        @Override public void setOnChangedListener(@NonNull Runnable onChanged) {
            gallery.setOnChangedListener(onChanged);
        }
        @Override public void loadFromSnapshotId(Long snapshotId) { gallery.loadFromSnapshotId(snapshotId); }
    }
}
