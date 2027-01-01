package org.ost.marketplace.ui.views.components.attachment;
import org.ost.marketplace.services.i18n.I18nKey;

import com.vaadin.flow.component.Key;
import com.vaadin.flow.component.html.Div;
import com.vaadin.flow.component.Component;
import com.vaadin.flow.component.html.ListItem;
import com.vaadin.flow.component.html.Span;
import com.vaadin.flow.component.html.UnorderedList;
import com.vaadin.flow.component.icon.VaadinIcon;
import com.vaadin.flow.component.orderedlayout.HorizontalLayout;
import com.vaadin.flow.component.textfield.TextField;
import com.vaadin.flow.component.upload.UploadButton;
import com.vaadin.flow.component.upload.UploadDropZone;
import com.vaadin.flow.component.upload.UploadFileList;
import com.vaadin.flow.component.upload.UploadManager;
import com.vaadin.flow.server.streams.UploadEvent;
import com.vaadin.flow.server.streams.UploadHandler;
import com.vaadin.flow.spring.annotation.SpringComponent;
import jakarta.annotation.PostConstruct;
import lombok.AccessLevel;
import lombok.NonNull;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.ost.platform.core.ComponentFactory;
import org.ost.marketplace.ui.views.components.EmptyStateView;
import org.ost.marketplace.ui.views.components.buttons.UiIconButton;
import org.ost.orchestrator.services.AttachmentMediaService;
import org.ost.platform.attachment.dto.AttachmentItemDto;
import org.ost.platform.attachment.dto.TempAttachmentDto;
import org.ost.platform.attachment.model.AttachmentAllowedContentTypes;
import org.ost.platform.attachment.model.AttachmentLimits;
import org.ost.marketplace.services.i18n.I18nService;
import org.ost.marketplace.ui.views.services.NotificationService;
import org.ost.platform.core.model.EntityType;
import org.springframework.context.annotation.Scope;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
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
    private final transient ComponentFactory<MediaViewer>              mediaViewerFactory;
    private final transient NotificationService                       notificationService;

    private UnorderedList    thumbnailsRow;
    private Span             title;
    private EmptyStateView    emptyState;
    private Div              body;
    private UploadManager    uploadManager;
    private UploadButton     uploadButton;
    private ListItem         addTile;
    private UploadDropZone   dropZone;
    private UploadFileList   fileList;
    private HorizontalLayout videoInput;
    private boolean          editMode;

    private EntityType entityType;
    private Long       entityId;

    private final List<TempAttachmentDto>   tempUploads            = new ArrayList<>();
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
        updateTitle();
        if (onChanged != null) onChanged.run();
    }

    private int totalItemCount() {
        return currentAttachments.size() + tempUploads.size();
    }

    private void updateTitle() {
        title.setText(editMode
                ? i18n.get(I18nKey.ATTACHMENT_GALLERY_COUNT, totalItemCount(), AttachmentLimits.MAX_FILES)
                : i18n.get(I18nKey.ATTACHMENT_GALLERY_TITLE));
    }

    List<AttachmentItemDto> viewerItems() {
        List<AttachmentItemDto> items = new ArrayList<>(currentAttachments);
        tempUploads.forEach(t -> items.add(toViewerItem(t)));
        return items;
    }

    private static AttachmentItemDto toViewerItem(TempAttachmentDto t) {
        return new AttachmentItemDto(null, t.tempUrl(), t.filename(), t.contentType());
    }

    private void openViewer(AttachmentItemDto item) {
        List<AttachmentItemDto> items = viewerItems();
        mediaViewerFactory.get().open(items, items.indexOf(item));
    }

    private void updateUploadLimit() {
        if (uploadManager != null) {
            boolean full = totalItemCount() >= MAX_GALLERY_ITEMS;
            // The manager stays enabled: Flow drops all-finished of a disabled one and the file list is never cleared
            uploadButton.setEnabled(!full);
            // Browser-only: the drop zone wraps the tiles, so a server setEnabled would disable every tile button
            dropZone.getElement().setProperty("disabled", full);
            // Shrinking the limit mid-batch makes the upload of queued files fail
            if (!uploadManager.isUploading()) {
                uploadManager.setMaxFiles(Math.max(0, MAX_GALLERY_ITEMS - totalItemCount()));
            }
        }
    }

    @PostConstruct
    private void init() {
        addClassName("attachment-gallery");
        setTestId("attachment-gallery");

        String galleryTitle = i18n.get(I18nKey.ATTACHMENT_GALLERY_TITLE);
        title = new Span(galleryTitle);
        title.addClassName("attachment-gallery__title");

        thumbnailsRow = new UnorderedList();
        thumbnailsRow.addClassName("attachment-gallery__thumbnails");
        // list-style: none drops the list role in Safari/VoiceOver, so the role is stated explicitly
        thumbnailsRow.getElement().setAttribute("role", "list");
        thumbnailsRow.getElement().setAttribute("aria-label", galleryTitle);

        emptyState = new EmptyStateView(VaadinIcon.PICTURE, i18n.get(I18nKey.ATTACHMENT_GALLERY_EMPTY), i18n.get(I18nKey.ATTACHMENT_GALLERY_EMPTY_HINT));
        emptyState.addClassName("attachment-gallery__empty");
        emptyState.setVisible(false);

        body = new Div(thumbnailsRow, emptyState);
        body.addClassName("attachment-gallery__body");

        add(title, body);
    }

    public void configureForView(@NonNull EntityType entityType, @NonNull Long entityId) {
        this.entityType = entityType;
        this.entityId   = entityId;
        this.editMode   = false;
        removeEditControlsIfPresent();
        refresh();
        updateTitle();
    }

    public void configureForEdit(@NonNull EntityType entityType, @NonNull Long entityId) {
        this.entityType    = entityType;
        this.entityId      = entityId;
        this.editMode      = true;
        this.tempSessionId = UUID.randomUUID().toString();
        tempUploads.clear();
        pendingDeletions.clear();
        changedInPlace = false;
        removeEditControlsIfPresent();
        buildEditControls();
        refresh();
        videoInput = buildVideoInput();
        add(videoInput);
        updateUploadLimit();
        updateTitle();
    }

    public void configureForCreate(@NonNull EntityType entityType, @NonNull String tempSessionId) {
        this.entityType    = entityType;
        this.entityId      = null;
        this.editMode      = true;
        this.tempSessionId = tempSessionId;
        tempUploads.clear();
        changedInPlace = false;
        removeEditControlsIfPresent();
        buildEditControls();
        clearItemTiles();
        showEmpty();
        videoInput = buildVideoInput();
        add(videoInput);
        updateUploadLimit();
        updateTitle();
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
        clearItemTiles();
        if (currentAttachments.isEmpty()) {
            showEmpty();
        } else {
            emptyState.setVisible(false);
            setVisible(true);
            currentAttachments.forEach(a -> addItemTile(buildThumbnail(a)));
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
        pendingDeletions.clear();
        this.entityId = entityId;
        if (hadChanges) {
            refresh();
        }
        updateTitle();
    }

    /** True while the gallery differs from the saved state: a loaded snapshot, a temp file, a deletion or an upload made straight into an existing entity. */
    public boolean hasPendingChanges() {
        return pendingSnapshotRestore || changedInPlace || !tempUploads.isEmpty() || !pendingDeletions.isEmpty();
    }

    public void discardTempUploads() {
        resetPendingChanges();
        refresh();
        updateTitle();
    }

    private void resetPendingChanges() {
        pendingSnapshotRestore = false;
        changedInPlace = false;
        if (!tempUploads.isEmpty()) {
            attachmentMediaService.discardTempUploads(tempUploads);
            tempUploads.clear();
        }
        pendingDeletions.clear();
    }

    private void refresh() {
        clearItemTiles();
        if (entityId == null) { showEmpty(); return; }
        currentAttachments.clear();
        currentAttachments.addAll(attachmentMediaService.getByEntityId(entityType, entityId));
        if (currentAttachments.isEmpty()) {
            showEmpty();
        } else {
            setVisible(true);
            emptyState.setVisible(false);
            currentAttachments.forEach(a -> addItemTile(buildThumbnail(a)));
        }
    }

    private AttachmentThumbnail buildThumbnail(AttachmentItemDto a) {
        if (editMode) {
            return thumbnailFactory.get().configureForEdit(a, () -> openViewer(a), () -> {
                pendingDeletions.add(a.id());
                currentAttachments.remove(a);
                if (totalItemCount() == 0) showEmpty();
                notifyChanged();
            });
        }
        return thumbnailFactory.get().configureForView(a, () -> openViewer(a));
    }

    private AttachmentThumbnail buildTempThumbnail(TempAttachmentDto temp) {
        AttachmentItemDto viewerItem = toViewerItem(temp);
        return thumbnailFactory.get().configureForTemp(temp, () -> openViewer(viewerItem), () -> {
            attachmentMediaService.discardTempUploads(List.of(temp));
            tempUploads.remove(temp);
            if (totalItemCount() == 0) showEmpty();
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
                                notificationService.error(I18nKey.ATTACHMENT_GALLERY_MAX_ITEMS);
                                return;
                            }
                            tempUploads.add(temp);
                            hideEmpty();
                            addItemTile(buildTempThumbnail(temp));
                            notifyChanged();
                        });
                    } else if (entityId != null) {
                        AttachmentItemDto saved = attachmentMediaService.upload(
                                entityType, entityId, filename, event.getInputStream(), size, contentType);
                        ui.access(() -> {
                            currentAttachments.add(saved);
                            changedInPlace = true;
                            hideEmpty();
                            addItemTile(buildThumbnail(saved));
                            notifyChanged();
                        });
                    }
                } catch (Exception e) {
                    log.error("Failed to upload attachment: {}", filename, e);
                    ui.access(() -> {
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
                    addItemTile(buildTempThumbnail(temp));
                    notifyChanged();
                } else if (entityId != null) {
                    AttachmentItemDto saved = attachmentMediaService.addVideo(entityType, entityId, val);
                    currentAttachments.add(saved);
                    changedInPlace = true;
                    hideEmpty();
                    addItemTile(buildThumbnail(saved));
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

        urlField.addKeyPressListener(Key.ENTER, _ -> addBtn.click());

        HorizontalLayout row = new HorizontalLayout(urlField, addBtn);
        row.setWidthFull();
        row.setPadding(false);
        row.addClassName("attachment-gallery__video-input");
        return row;
    }

    private void removeEditControlsIfPresent() {
        if (dropZone   != null) { dropZone.removeFromParent();   dropZone   = null; }
        if (fileList   != null) { fileList.removeFromParent();   fileList   = null; }
        if (addTile    != null) { addTile.removeFromParent();    addTile    = null; }
        uploadButton = null;
        if (videoInput != null) { videoInput.removeFromParent(); videoInput = null; }
        uploadManager = null;
        body.removeFromParent();
        addComponentAtIndex(1, body);
    }

    private void buildEditControls() {
        uploadManager = new UploadManager(this, buildUploadHandler());
        uploadManager.setAcceptedMimeTypes(AttachmentAllowedContentTypes.VALUES.toArray(String[]::new));
        uploadManager.setMaxFileSize(AttachmentLimits.MAX_FILE_SIZE);
        uploadManager.setMaxFiles(AttachmentLimits.MAX_FILES);
        uploadManager.addAllFinishedListener(_ -> onAllFinished());
        uploadManager.addFileRejectedListener(event -> onFileRejected(event.getReason()));

        uploadButton = new UploadButton(i18n.get(I18nKey.ATTACHMENT_GALLERY_ADD), uploadManager);
        addTile = new ListItem(uploadButton);
        addTile.addClassName("attachment-gallery__add");
        thumbnailsRow.add(addTile);

        dropZone = new UploadDropZone(body, uploadManager);
        fileList = new UploadFileList(uploadManager);
        addComponentAtIndex(1, dropZone);
        addComponentAtIndex(2, fileList);
    }

    // The tiles are the only record of the gallery; file-list rows are transient progress, cleared with the limit reapplied once no upload is running
    void onAllFinished() {
        if (!uploadManager.isUploading()) {
            uploadManager.clearFileList();
            updateUploadLimit();
        }
    }

    void onFileRejected(@NonNull UploadManager.FileRejectionReason reason) {
        notificationService.error(switch (reason) {
            case TOO_MANY_FILES -> I18nKey.ATTACHMENT_GALLERY_MAX_ITEMS;
            case FILE_TOO_LARGE -> I18nKey.ATTACHMENT_GALLERY_FILE_TOO_LARGE;
            case INCORRECT_FILE_TYPE -> I18nKey.ATTACHMENT_GALLERY_FILE_TYPE;
            case UNKNOWN -> I18nKey.ATTACHMENT_GALLERY_UPLOAD_ERROR;
        });
    }

    private void addItemTile(Component tile) {
        if (addTile == null) {
            thumbnailsRow.add(tile);
        } else {
            thumbnailsRow.getElement().insertChild(thumbnailsRow.getElement().getChildCount() - 1, tile.getElement());
        }
    }

    private void clearItemTiles() {
        thumbnailsRow.getChildren().filter(tile -> tile != addTile).toList().forEach(thumbnailsRow::remove);
    }

    private void showEmpty() {
        if (!editMode) { setVisible(false); return; }
        emptyState.setVisible(true);
    }

    private void hideEmpty() { emptyState.setVisible(false); }
}
