package org.ost.marketplace.ui.views.components.attachment;
import org.ost.marketplace.services.i18n.I18nKey;

import com.vaadin.flow.component.html.Div;
import com.vaadin.flow.component.html.Span;
import com.vaadin.flow.component.html.UnorderedList;
import com.vaadin.flow.component.icon.VaadinIcon;
import com.vaadin.flow.component.orderedlayout.HorizontalLayout;
import com.vaadin.flow.component.textfield.TextField;
import com.vaadin.flow.component.upload.Upload;
import com.vaadin.flow.server.streams.UploadEvent;
import com.vaadin.flow.server.streams.UploadHandler;
import com.vaadin.flow.spring.annotation.SpringComponent;
import jakarta.annotation.PostConstruct;
import lombok.AccessLevel;
import lombok.NonNull;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.ost.platform.core.ComponentFactory;
import org.ost.marketplace.ui.core.UiComponentFactory;
import org.ost.marketplace.ui.views.components.buttons.UiIconButton;
import org.ost.orchestrator.services.AttachmentMediaService;
import org.ost.platform.attachment.dto.AttachmentItemDto;
import org.ost.platform.attachment.dto.TempAttachmentDto;
import org.ost.platform.attachment.model.AttachmentLimits;
import org.ost.marketplace.services.i18n.I18nService;
import org.ost.marketplace.ui.views.services.NotificationService;
import org.ost.platform.core.model.EntityType;
import org.springframework.context.annotation.Scope;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

/** Attachment thumbnail strip for an entity, configured per call for view, edit or create mode. */
@Slf4j
@SpringComponent
@Scope("prototype")
@RequiredArgsConstructor(access = AccessLevel.PRIVATE)
public class AttachmentGallery extends Div {

    private static final int MAX_GALLERY_ITEMS = AttachmentLimits.MAX_FILES;

    private final transient AttachmentMediaService                    attachmentMediaService;
    private final transient I18nService                               i18n;
    private final transient ComponentFactory<AttachmentThumbnail>   thumbnailFactory;
    private final transient UiComponentFactory<AttachmentLightbox, AttachmentLightbox.Parameters>    lightboxFactory;
    private final transient NotificationService                       notificationService;

    private UnorderedList    thumbnailsRow;
    private Span             emptyState;
    private Upload           uploadButton;
    private HorizontalLayout videoInput;
    private boolean          editMode;

    private EntityType entityType;
    private Long       entityId;

    private final List<TempAttachmentDto>   tempUploads            = new ArrayList<>();
    private final Set<TempAttachmentDto>    tempFileSet            = new HashSet<>();
    private final List<AttachmentItemDto>   currentAttachments     = new ArrayList<>();
    private final List<Long>                pendingDeletions       = new ArrayList<>();
    private       boolean                   pendingSnapshotRestore  = false;
    private       boolean                   changedInPlace          = false;
    private String   tempSessionId;
    private transient Runnable onChanged;

    public void setOnChangedListener(Runnable onChanged) {
        this.onChanged = onChanged;
    }

    private void notifyChanged() {
        updateUploadLimit();
        if (onChanged != null) onChanged.run();
    }

    private int totalItemCount() {
        return currentAttachments.size() + tempUploads.size();
    }

    private void updateUploadLimit() {
        if (uploadButton != null) {
            uploadButton.setMaxFiles(Math.max(0, MAX_GALLERY_ITEMS - totalItemCount() + tempFileSet.size()));
        }
    }

    @PostConstruct
    private void init() {
        addClassName("attachment-gallery");
        setTestId("attachment-gallery");

        String galleryTitle = i18n.get(I18nKey.ATTACHMENT_GALLERY_TITLE);
        Span title = new Span(galleryTitle);
        title.addClassName("attachment-gallery__title");

        thumbnailsRow = new UnorderedList();
        thumbnailsRow.addClassName("attachment-gallery__thumbnails");
        // list-style: none drops the list role in Safari/VoiceOver, so the role is stated explicitly
        thumbnailsRow.getElement().setAttribute("role", "list");
        thumbnailsRow.getElement().setAttribute("aria-label", galleryTitle);

        emptyState = new Span(i18n.get(I18nKey.ATTACHMENT_GALLERY_EMPTY));
        emptyState.addClassName("attachment-gallery__empty");
        emptyState.setVisible(false);

        add(title, thumbnailsRow, emptyState);
    }

    public void configureForView(@NonNull EntityType entityType, @NonNull Long entityId) {
        this.entityType = entityType;
        this.entityId   = entityId;
        this.editMode   = false;
        refresh();
    }

    public void configureForEdit(@NonNull EntityType entityType, @NonNull Long entityId) {
        this.entityType    = entityType;
        this.entityId      = entityId;
        this.editMode      = true;
        this.tempSessionId = UUID.randomUUID().toString();
        tempUploads.clear();
        tempFileSet.clear();
        pendingDeletions.clear();
        changedInPlace = false;
        removeEditControlsIfPresent();
        refresh();
        uploadButton = new AttachmentUploadButton(buildUploadHandler());
        videoInput   = buildVideoInput();
        add(uploadButton, videoInput);
        updateUploadLimit();
    }

    public void configureForCreate(@NonNull EntityType entityType, @NonNull String tempSessionId) {
        this.entityType    = entityType;
        this.entityId      = null;
        this.editMode      = true;
        this.tempSessionId = tempSessionId;
        tempUploads.clear();
        tempFileSet.clear();
        changedInPlace = false;
        removeEditControlsIfPresent();
        thumbnailsRow.removeAll();
        showEmpty();
        uploadButton = new AttachmentUploadButton(buildUploadHandler());
        videoInput   = buildVideoInput();
        add(uploadButton, videoInput);
        updateUploadLimit();
    }

    public void loadFromSnapshotId(Long attachmentSnapshotId) {
        if (attachmentSnapshotId == null) return;
        Optional<String[]> maybeUrls = attachmentMediaService.getUrlsBySnapshotId(entityType, entityId, attachmentSnapshotId);
        if (maybeUrls.isEmpty()) return;
        String[] urls = maybeUrls.get();
        resetPendingChanges();
        pendingSnapshotRestore = true;
        currentAttachments.clear();
        if (urls.length > 0) {
            currentAttachments.addAll(attachmentMediaService.getByEntityAndUrls(entityType, entityId, urls));
        }
        thumbnailsRow.removeAll();
        if (currentAttachments.isEmpty()) {
            showEmpty();
        } else {
            emptyState.setVisible(false);
            setVisible(true);
            currentAttachments.forEach(a -> thumbnailsRow.add(buildThumbnail(a)));
        }
        notifyChanged();
    }

    public Long commitTempUploads(@NonNull EntityType entityType, @NonNull Long entityId) {
        if (pendingSnapshotRestore) {
            String[] targetUrls = currentAttachments.stream().map(AttachmentItemDto::url).toArray(String[]::new);
            attachmentMediaService.restoreToUrls(entityType, entityId, targetUrls);
            if (tempUploads.isEmpty()) {
                attachmentMediaService.captureSnapshot(entityType, entityId);
            } else {
                attachmentMediaService.commitTempUploads(entityType, entityId, tempUploads);
            }
            return attachmentMediaService.getLatestSnapshotId(entityType, entityId);
        }
        boolean isCreate = (this.entityId == null);
        if (tempUploads.isEmpty() && pendingDeletions.isEmpty()) return null;
        pendingDeletions.forEach(attachmentMediaService::delete);
        if (!tempUploads.isEmpty()) {
            attachmentMediaService.commitTempUploads(entityType, entityId, tempUploads);
        } else if (!isCreate) {
            attachmentMediaService.captureSnapshot(entityType, entityId);
        }
        return attachmentMediaService.getLatestSnapshotId(entityType, entityId);
    }

    /** Forgets the pending changes once the save that committed them has succeeded, so a failed save leaves them for the next attempt. */
    public void completeCommit(@NonNull Long entityId) {
        boolean hadChanges = hasPendingChanges();
        pendingSnapshotRestore = false;
        changedInPlace = false;
        tempUploads.clear();
        tempFileSet.clear();
        pendingDeletions.clear();
        this.entityId = entityId;
        if (hadChanges) {
            refresh();
        }
    }

    /** True while the gallery differs from the saved state: a loaded snapshot, a temp file, a deletion or an upload made straight into an existing entity. */
    public boolean hasPendingChanges() {
        return pendingSnapshotRestore || changedInPlace || !tempUploads.isEmpty() || !pendingDeletions.isEmpty();
    }

    public void discardTempUploads() {
        resetPendingChanges();
        refresh();
    }

    private void resetPendingChanges() {
        pendingSnapshotRestore = false;
        changedInPlace = false;
        if (!tempUploads.isEmpty()) {
            attachmentMediaService.discardTempUploads(tempUploads);
            tempUploads.clear();
            tempFileSet.clear();
        }
        pendingDeletions.clear();
    }

    private void refresh() {
        thumbnailsRow.removeAll();
        if (entityId == null) { showEmpty(); return; }
        currentAttachments.clear();
        currentAttachments.addAll(attachmentMediaService.getByEntityId(entityType, entityId));
        if (currentAttachments.isEmpty()) {
            showEmpty();
        } else {
            setVisible(true);
            emptyState.setVisible(false);
            currentAttachments.forEach(a -> thumbnailsRow.add(buildThumbnail(a)));
        }
    }

    private AttachmentThumbnail buildThumbnail(AttachmentItemDto a) {
        if (editMode) {
            return thumbnailFactory.get().configureForEdit(a, () -> {
                pendingDeletions.add(a.id());
                currentAttachments.remove(a);
                if (thumbnailsRow.getElement().getChildCount() == 0) showEmpty();
                notifyChanged();
            });
        }
        return thumbnailFactory.get().configureForView(a, () -> openLightbox(a));
    }

    private void openLightbox(AttachmentItemDto a) {
        getUI().ifPresent(ui -> {
            AttachmentLightbox lightbox = lightboxFactory.build(new AttachmentLightbox.Parameters(a));
            ui.getElement().appendChild(lightbox.getElement());
        });
    }

    private AttachmentThumbnail buildTempThumbnail(TempAttachmentDto temp) {
        return thumbnailFactory.get().configureForTemp(temp, () -> {
            attachmentMediaService.discardTempUploads(List.of(temp));
            tempUploads.remove(temp);
            tempFileSet.remove(temp);
            if (thumbnailsRow.getElement().getChildCount() == 0) showEmpty();
            notifyChanged();
        });
    }

    private UploadHandler buildUploadHandler() {
        return new UploadHandler() {
            @Override public long getFileSizeMax()  { return AttachmentLimits.MAX_FILE_SIZE; }
            @Override public long getFileCountMax() { return AttachmentLimits.MAX_FILES; }

            @Override
            public void handleUploadRequest(UploadEvent event) {
                String filename    = event.getFileName();
                String contentType = event.getContentType();
                long   size        = event.getFileSize();
                var    ui          = event.getUI();
                try {
                    if (tempSessionId != null) {
                        TempAttachmentDto temp = attachmentMediaService.uploadTemp(
                                tempSessionId, filename, event.getInputStream(), size, contentType);
                        ui.access(() -> {
                            if (totalItemCount() >= MAX_GALLERY_ITEMS) {
                                attachmentMediaService.discardTempUploads(List.of(temp));
                                return;
                            }
                            tempUploads.add(temp);
                            tempFileSet.add(temp);
                            hideEmpty();
                            thumbnailsRow.add(buildTempThumbnail(temp));
                            notifyChanged();
                        });
                    } else if (entityId != null) {
                        AttachmentItemDto saved = attachmentMediaService.upload(
                                entityType, entityId, filename, event.getInputStream(), size, contentType);
                        ui.access(() -> {
                            currentAttachments.add(saved);
                            changedInPlace = true;
                            hideEmpty();
                            thumbnailsRow.add(buildThumbnail(saved));
                            notifyChanged();
                        });
                    }
                } catch (Exception e) {
                    log.error("Failed to upload attachment: {}", filename, e);
                    ui.access(() -> {
                        uploadButton.clearFileList();
                        // The file input keeps its choice, and a browser sends no change when the same file is chosen again.
                        uploadButton.getElement().executeJs(
                                "const input = this.querySelector('input[type=\"file\"]') || this.shadowRoot.querySelector('input[type=\"file\"]');"
                                        + " if (input) input.value = '';");
                        notificationService.failure(I18nKey.ATTACHMENT_GALLERY_UPLOAD_ERROR, e);
                    });
                }
            }
        };
    }

    private HorizontalLayout buildVideoInput() {
        TextField urlField = new TextField();
        String videoUrlLabel = i18n.get(I18nKey.ATTACHMENT_VIDEO_PLACEHOLDER);
        urlField.setPlaceholder(videoUrlLabel);
        urlField.setAriaLabel(videoUrlLabel);
        urlField.setWidthFull();

        UiIconButton addBtn = new UiIconButton(i18n.get(I18nKey.ATTACHMENT_VIDEO_ADD_TOOLTIP), VaadinIcon.PLUS.create());
        addBtn.addClickListener(_ -> {
            try {
                String val = urlField.getValue();
                if (totalItemCount() >= MAX_GALLERY_ITEMS) {
                    notificationService.error(I18nKey.ATTACHMENT_GALLERY_MAX_ITEMS);
                    return;
                }
                if (tempSessionId != null) {
                    TempAttachmentDto temp = attachmentMediaService.addVideoTemp(val);
                    tempUploads.add(temp);
                    hideEmpty();
                    thumbnailsRow.add(buildTempThumbnail(temp));
                    notifyChanged();
                } else if (entityId != null) {
                    AttachmentItemDto saved = attachmentMediaService.addVideo(entityType, entityId, val);
                    currentAttachments.add(saved);
                    changedInPlace = true;
                    hideEmpty();
                    thumbnailsRow.add(buildThumbnail(saved));
                    notifyChanged();
                }
                urlField.clear();
            } catch (IllegalArgumentException _) {
                notificationService.error(I18nKey.ATTACHMENT_VIDEO_INVALID);
            } catch (Exception e) {
                log.error("Failed to add a video", e);
                notificationService.failure(I18nKey.ATTACHMENT_GALLERY_VIDEO_ERROR, e);
            }
        });

        HorizontalLayout row = new HorizontalLayout(urlField, addBtn);
        row.setWidthFull();
        row.setPadding(false);
        row.addClassName("attachment-gallery__video-input");
        return row;
    }

    private void removeEditControlsIfPresent() {
        if (uploadButton != null) { uploadButton.removeFromParent(); uploadButton = null; }
        if (videoInput   != null) { videoInput.removeFromParent();   videoInput   = null; }
    }

    private void showEmpty() {
        if (!editMode) { setVisible(false); return; }
        emptyState.setVisible(true);
    }

    private void hideEmpty() { emptyState.setVisible(false); }
}
