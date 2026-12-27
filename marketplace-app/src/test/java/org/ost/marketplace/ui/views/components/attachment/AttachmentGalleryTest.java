package org.ost.marketplace.ui.views.components.attachment;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Answers;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.ost.marketplace.services.i18n.I18nService;
import org.ost.marketplace.ui.views.services.NotificationService;
import org.ost.orchestrator.services.AttachmentMediaService;
import org.ost.platform.attachment.dto.AttachmentItemDto;
import org.ost.platform.attachment.dto.TempAttachmentDto;
import org.ost.platform.attachment.model.AttachmentLimits;
import org.ost.marketplace.services.i18n.I18nKey;
import com.vaadin.flow.component.HasEnabled;
import com.vaadin.flow.component.UI;
import com.vaadin.flow.dom.Element;
import com.vaadin.flow.component.html.ListItem;
import com.vaadin.flow.component.html.Span;
import com.vaadin.flow.component.html.UnorderedList;
import com.vaadin.flow.component.icon.Icon;
import com.vaadin.flow.component.upload.UploadButton;
import com.vaadin.flow.component.upload.UploadDropZone;
import com.vaadin.flow.component.upload.UploadManager;
import org.ost.platform.core.ComponentFactory;
import org.ost.platform.core.model.EntityType;
import org.springframework.test.util.ReflectionTestUtils;

import java.lang.ref.Reference;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.RETURNS_SELF;
import static org.mockito.Mockito.clearInvocations;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/** After a snapshot restore the gallery records the id of the state it really saved, not the id of the snapshot it was loaded from, and it forgets its pending changes only when the save that committed them succeeded. */
@ExtendWith(MockitoExtension.class)
class AttachmentGalleryTest {

    private static final Long AD_ID = 7L;
    private static final Long LOADED_SNAPSHOT_ID = 100L;
    private static final Long NEW_SNAPSHOT_ID = 101L;

    @Mock private AttachmentMediaService attachmentMediaService;
    @Mock(answer = Answers.RETURNS_SMART_NULLS) private I18nService i18n;
    @Mock private ComponentFactory<AttachmentThumbnail> thumbnailFactory;
    @Mock private ComponentFactory<MediaViewer> mediaViewerFactory;
    @Mock private NotificationService notificationService;

    private AttachmentGallery gallery;

    @BeforeEach
    void setUp() throws Exception {
        var constructor = AttachmentGallery.class.getDeclaredConstructors()[0];
        constructor.setAccessible(true);
        gallery = (AttachmentGallery) constructor.newInstance(attachmentMediaService, i18n, thumbnailFactory, mediaViewerFactory, notificationService);
        ReflectionTestUtils.invokeMethod(gallery, "init");
        ReflectionTestUtils.setField(gallery, "entityType", EntityType.ADVERTISEMENT);
        ReflectionTestUtils.setField(gallery, "entityId", AD_ID);
        lenient().when(attachmentMediaService.getLatestSnapshotId(EntityType.ADVERTISEMENT, AD_ID)).thenReturn(NEW_SNAPSHOT_ID);
    }

    @SuppressWarnings("unchecked")
    private <T> T field(String name) {
        return (T) ReflectionTestUtils.getField(gallery, name);
    }

    private void loadedFromSnapshotWithNoItemsLeft() {
        when(attachmentMediaService.getUrlsBySnapshotId(EntityType.ADVERTISEMENT, AD_ID, LOADED_SNAPSHOT_ID)).thenReturn(Optional.of(new String[0]));
        gallery.loadFromSnapshotId(LOADED_SNAPSHOT_ID);
    }

    @Test
    void commitTempUploads_restoreWithoutNewFiles_capturesASnapshotAndReturnsItsId() {
        loadedFromSnapshotWithNoItemsLeft();

        Long recorded = gallery.commitTempUploads(EntityType.ADVERTISEMENT, AD_ID);

        var order = inOrder(attachmentMediaService);
        order.verify(attachmentMediaService).restoreToUrls(eq(EntityType.ADVERTISEMENT), eq(AD_ID), any());
        order.verify(attachmentMediaService).captureSnapshot(EntityType.ADVERTISEMENT, AD_ID);
        assertThat(recorded).isEqualTo(NEW_SNAPSHOT_ID);
    }

    @Test
    void commitTempUploads_restoreWithNewFiles_commitsThemAndReturnsTheLatestId() {
        loadedFromSnapshotWithNoItemsLeft();
        Object pending = ReflectionTestUtils.getField(gallery, "tempUploads");
        ReflectionTestUtils.invokeMethod(pending, "add", mock(TempAttachmentDto.class));

        Long recorded = gallery.commitTempUploads(EntityType.ADVERTISEMENT, AD_ID);

        verify(attachmentMediaService).commitTempUploads(eq(EntityType.ADVERTISEMENT), eq(AD_ID), any());
        verify(attachmentMediaService, never()).captureSnapshot(any(), any());
        assertThat(recorded).isEqualTo(NEW_SNAPSHOT_ID);
    }

    @Test
    void commitTempUploads_keepsThePendingChangesUntilCompleteCommit() {
        loadedFromSnapshotWithNoItemsLeft();
        Object pending = ReflectionTestUtils.getField(gallery, "tempUploads");
        ReflectionTestUtils.invokeMethod(pending, "add", mock(TempAttachmentDto.class));

        gallery.commitTempUploads(EntityType.ADVERTISEMENT, AD_ID);

        assertThat(ReflectionTestUtils.<Boolean>invokeMethod(pending, "isEmpty")).isFalse();
        assertThat(gallery.hasPendingChanges()).isTrue();

        gallery.completeCommit(AD_ID);

        assertThat(ReflectionTestUtils.<Boolean>invokeMethod(pending, "isEmpty")).isTrue();
        assertThat(gallery.hasPendingChanges()).isFalse();
    }

    @Test
    void commitTempUploads_savedAgainAfterAFailedSave_repeatsTheWholeCommit() {
        loadedFromSnapshotWithNoItemsLeft();

        gallery.commitTempUploads(EntityType.ADVERTISEMENT, AD_ID);
        gallery.commitTempUploads(EntityType.ADVERTISEMENT, AD_ID);

        verify(attachmentMediaService, times(2)).restoreToUrls(eq(EntityType.ADVERTISEMENT), eq(AD_ID), any());
    }

    @Test
    void hasPendingChanges_aTempFileAddedAndRemovedAgain_isFalse() {
        Object pending = ReflectionTestUtils.getField(gallery, "tempUploads");
        TempAttachmentDto temp = mock(TempAttachmentDto.class);

        assertThat(gallery.hasPendingChanges()).isFalse();
        ReflectionTestUtils.invokeMethod(pending, "add", temp);
        assertThat(gallery.hasPendingChanges()).isTrue();
        ReflectionTestUtils.invokeMethod(pending, "remove", temp);

        assertThat(gallery.hasPendingChanges()).isFalse();
    }

    @Test
    void hasPendingChanges_aLoadedSnapshotOrAPendingDeletion_isTrue() {
        loadedFromSnapshotWithNoItemsLeft();
        assertThat(gallery.hasPendingChanges()).isTrue();

        gallery.discardTempUploads();
        assertThat(gallery.hasPendingChanges()).isFalse();

        Object deletions = ReflectionTestUtils.getField(gallery, "pendingDeletions");
        ReflectionTestUtils.invokeMethod(deletions, "add", 5L);
        assertThat(gallery.hasPendingChanges()).isTrue();
    }

    @Test
    void commitTempUploads_itemRemovedAfterLoadingTheSnapshot_restoresExactlyTheRemainingUrls() {
        loadedFromSnapshotWithNoItemsLeft();
        Object remaining = ReflectionTestUtils.getField(gallery, "currentAttachments");
        ReflectionTestUtils.invokeMethod(remaining, "add", new AttachmentItemDto(1L, "https://img.test/kept.png", "kept.png", "image/png"));

        gallery.commitTempUploads(EntityType.ADVERTISEMENT, AD_ID);

        ArgumentCaptor<String[]> targetUrls = ArgumentCaptor.forClass(String[].class);
        verify(attachmentMediaService).restoreToUrls(eq(EntityType.ADVERTISEMENT), eq(AD_ID), targetUrls.capture());
        assertThat(targetUrls.getValue()).containsExactly("https://img.test/kept.png");
    }

    @Test
    void commitTempUploads_twoRestoresInARow_eachRecordsItsOwnLatestId() {
        when(attachmentMediaService.getLatestSnapshotId(EntityType.ADVERTISEMENT, AD_ID)).thenReturn(NEW_SNAPSHOT_ID, NEW_SNAPSHOT_ID + 1);
        loadedFromSnapshotWithNoItemsLeft();
        Long first = gallery.commitTempUploads(EntityType.ADVERTISEMENT, AD_ID);
        loadedFromSnapshotWithNoItemsLeft();

        Long second = gallery.commitTempUploads(EntityType.ADVERTISEMENT, AD_ID);

        assertThat(first).isEqualTo(NEW_SNAPSHOT_ID);
        assertThat(second).isEqualTo(NEW_SNAPSHOT_ID + 1);
    }

    @Test
    void commitTempUploads_noRestoreAndNoChange_returnsNothingAndSavesNothing() {
        Long recorded = gallery.commitTempUploads(EntityType.ADVERTISEMENT, AD_ID);

        assertThat(recorded).isNull();
        verify(attachmentMediaService, never()).captureSnapshot(any(), any());
    }

    @Test
    void loadFromSnapshotId_loadedSnapshot_doesNotReloadTheSavedGallery() {
        clearInvocations(attachmentMediaService);
        when(attachmentMediaService.getUrlsBySnapshotId(EntityType.ADVERTISEMENT, AD_ID, LOADED_SNAPSHOT_ID)).thenReturn(Optional.of(new String[0]));

        gallery.loadFromSnapshotId(LOADED_SNAPSHOT_ID);

        verify(attachmentMediaService, never()).getByEntityId(any(), any());
    }

    @Test
    void loadFromSnapshotId_snapshotNotFound_leavesTheGalleryUntouchedAndLaterCommitDoesNotRestore() {
        AttachmentItemDto kept = new AttachmentItemDto(1L, "https://img.test/kept.png", "kept.png", "image/png");
        Object shown = ReflectionTestUtils.getField(gallery, "currentAttachments");
        ReflectionTestUtils.invokeMethod(shown, "add", kept);
        when(attachmentMediaService.getUrlsBySnapshotId(EntityType.ADVERTISEMENT, AD_ID, LOADED_SNAPSHOT_ID)).thenReturn(Optional.empty());

        gallery.loadFromSnapshotId(LOADED_SNAPSHOT_ID);
        Long recorded = gallery.commitTempUploads(EntityType.ADVERTISEMENT, AD_ID);

        assertThat(ReflectionTestUtils.<Boolean>invokeMethod(shown, "contains", kept)).isTrue();
        assertThat(ReflectionTestUtils.<Integer>invokeMethod(shown, "size")).isEqualTo(1);
        assertThat(recorded).isNull();
        verify(attachmentMediaService, never()).discardTempUploads(any());
        verify(attachmentMediaService, never()).restoreToUrls(any(), any(), any());
    }

    @Test
    void viewerItems_savedItemsInOrderThenTempItemsMapped() {
        AttachmentItemDto first = new AttachmentItemDto(1L, "https://img.test/a.png", "a.png", "image/png");
        AttachmentItemDto second = new AttachmentItemDto(2L, "https://img.test/b.png", "b.png", "image/png");
        List<AttachmentItemDto> saved = field("currentAttachments");
        saved.add(first);
        saved.add(second);
        List<TempAttachmentDto> temps = field("tempUploads");
        temps.add(new TempAttachmentDto("https://tmp.test/c.mp4", "c.mp4", "video/mp4", 5L));

        assertThat(gallery.viewerItems()).containsExactly(
                first, second, new AttachmentItemDto(null, "https://tmp.test/c.mp4", "c.mp4", "video/mp4"));
    }

    @Test
    void title_inEditMode_showsTheItemCountAndFollowsChanges() {
        when(i18n.get(I18nKey.ATTACHMENT_GALLERY_COUNT, 0, AttachmentLimits.MAX_FILES)).thenReturn("Gallery 0 / 10");
        when(i18n.get(I18nKey.ATTACHMENT_GALLERY_COUNT, 1, AttachmentLimits.MAX_FILES)).thenReturn("Gallery 1 / 10");
        ReflectionTestUtils.setField(gallery, "editMode", true);
        Span title = field("title");

        ReflectionTestUtils.invokeMethod(gallery, "notifyChanged");
        assertThat(title.getText()).isEqualTo("Gallery 0 / 10");

        List<AttachmentItemDto> saved = field("currentAttachments");
        saved.add(new AttachmentItemDto(1L, "https://img.test/a.png", "a.png", "image/png"));
        ReflectionTestUtils.invokeMethod(gallery, "notifyChanged");
        assertThat(title.getText()).isEqualTo("Gallery 1 / 10");
    }

    @Test
    void loadFromSnapshotId_restoredItems_areShownAsSavedOnes() {
        ReflectionTestUtils.setField(gallery, "editMode", true);
        AttachmentThumbnail thumbnail = mock(AttachmentThumbnail.class, RETURNS_SELF);
        when(thumbnail.getElement()).thenReturn(new Element("li"));
        when(thumbnailFactory.get()).thenReturn(thumbnail);
        MediaViewer viewer = mock(MediaViewer.class);
        when(mediaViewerFactory.get()).thenReturn(viewer);
        when(i18n.get(I18nKey.ATTACHMENT_GALLERY_COUNT, 2, AttachmentLimits.MAX_FILES)).thenReturn("Gallery 2 / 10");
        AttachmentItemDto first = new AttachmentItemDto(1L, "https://img.test/a.png", "a.png", "image/png");
        AttachmentItemDto second = new AttachmentItemDto(2L, "https://img.test/b.png", "b.png", "image/png");
        String[] urls = {first.url(), second.url()};
        when(attachmentMediaService.getUrlsBySnapshotId(EntityType.ADVERTISEMENT, AD_ID, LOADED_SNAPSHOT_ID)).thenReturn(Optional.of(urls));
        when(attachmentMediaService.getByEntityAndUrls(EntityType.ADVERTISEMENT, AD_ID, urls)).thenReturn(List.of(first, second));

        gallery.loadFromSnapshotId(LOADED_SNAPSHOT_ID);

        Span title = field("title");
        ArgumentCaptor<Runnable> onOpen = ArgumentCaptor.forClass(Runnable.class);
        verify(thumbnail).configureForEdit(eq(first), onOpen.capture(), any(Runnable.class));
        onOpen.getValue().run();
        assertThat(gallery.viewerItems()).containsExactly(first, second);
        assertThat(title.getText()).isEqualTo("Gallery 2 / 10");
        verify(viewer).open(List.of(first, second), 0);
    }

    private static List<AttachmentItemDto> imageAndVideos() {
        return List.of(image(1),
                new AttachmentItemDto(2L, "https://www.youtube.com/watch?v=dQw4w9WgXcQ", "clip", "video/youtube"),
                new AttachmentItemDto(3L, "https://vimeo.com/1", "vimeo", "video/embed"),
                new AttachmentItemDto(4L, "https://img.test/d.mp4", "d.mp4", "video/mp4"));
    }

    @Test
    void thumbnail_playIconOverlay_onlyForAVideoWithItsOwnPoster() throws Exception {
        var thumbnailConstructor = AttachmentThumbnail.class.getDeclaredConstructors()[0];
        thumbnailConstructor.setAccessible(true);
        List<Boolean> overlays = new ArrayList<>();
        for (AttachmentItemDto item : imageAndVideos()) {
            AttachmentThumbnail thumbnail = (AttachmentThumbnail) thumbnailConstructor.newInstance(i18n);
            thumbnail.configureForView(item, () -> { });
            overlays.add(thumbnail.getChildren()
                    .flatMap(com.vaadin.flow.component.Component::getChildren)
                    .anyMatch(Icon.class::isInstance));
        }

        assertThat(overlays).containsExactly(false, true, false, false);
    }

    @Test
    void viewerItem_ownPoster_onlyForAnImageAndYoutube() {
        MediaViewer viewer = new MediaViewer(i18n);

        List<Boolean> ownPosters = imageAndVideos().stream()
                .map(item -> ReflectionTestUtils.<MediaViewer.Item>invokeMethod(viewer, "toItem", item, 1, 4).ownPoster())
                .toList();

        assertThat(ownPosters).containsExactly(true, true, false, false);
    }

    private UploadManager mockUploadControls() {
        UploadManager manager = mock(UploadManager.class);
        ReflectionTestUtils.setField(gallery, "uploadManager", manager);
        ReflectionTestUtils.setField(gallery, "uploadButton", mock(UploadButton.class));
        UploadDropZone dropZone = mock(UploadDropZone.class);
        lenient().when(dropZone.getElement()).thenReturn(new Element("vaadin-upload-drop-zone"));
        ReflectionTestUtils.setField(gallery, "dropZone", dropZone);
        return manager;
    }

    private static AttachmentItemDto image(int i) {
        return new AttachmentItemDto((long) i, "https://img.test/" + i + ".png", i + ".png", "image/png");
    }

    @Test
    void updateUploadLimit_followsTheItemCountAndBlocksAddingWhenFull() {
        UploadManager manager = mockUploadControls();
        UploadButton button = field("uploadButton");
        UploadDropZone dropZone = field("dropZone");
        List<AttachmentItemDto> saved = field("currentAttachments");

        for (int i = 1; i <= AttachmentLimits.MAX_FILES; i++) {
            saved.add(image(i));
            ReflectionTestUtils.invokeMethod(gallery, "updateUploadLimit");
            verify(manager).setMaxFiles(AttachmentLimits.MAX_FILES - i);
            verify(button).setEnabled(i < AttachmentLimits.MAX_FILES);
            assertThat(dropZone.getElement().getProperty("disabled", false)).isEqualTo(i == AttachmentLimits.MAX_FILES);
            clearInvocations(manager, button);
        }
        verify(manager, never()).setEnabled(anyBoolean());
    }

    @Test
    void updateUploadLimit_countsTempUploadsAgainstTheLimit() {
        UploadManager manager = mockUploadControls();
        List<TempAttachmentDto> temps = field("tempUploads");

        for (int i = 1; i <= 3; i++) {
            temps.add(new TempAttachmentDto("https://tmp.test/" + i + ".png", i + ".png", "image/png", 5L));
        }
        ReflectionTestUtils.invokeMethod(gallery, "updateUploadLimit");

        verify(manager).setMaxFiles(AttachmentLimits.MAX_FILES - 3);
        verify((UploadButton) field("uploadButton")).setEnabled(true);
    }

    @Test
    void updateUploadLimit_whileUploading_keepsTheManagerLimit() {
        UploadManager manager = mockUploadControls();
        when(manager.isUploading()).thenReturn(true);

        ReflectionTestUtils.invokeMethod(gallery, "updateUploadLimit");

        verify(manager, never()).setMaxFiles(anyInt());
    }

    @Test
    void updateUploadLimit_fullGallery_keepsTheTileButtonsEnabled() throws Exception {
        UI ui = new UI();
        UI.setCurrent(ui);
        try {
            var thumbnailConstructor = AttachmentThumbnail.class.getDeclaredConstructors()[0];
            thumbnailConstructor.setAccessible(true);
            ReflectionTestUtils.setField(gallery, "editMode", true);
            ReflectionTestUtils.invokeMethod(gallery, "buildEditControls");
            List<AttachmentItemDto> saved = field("currentAttachments");
            List<HasEnabled> tileButtons = new ArrayList<>();
            for (int i = 1; i <= AttachmentLimits.MAX_FILES; i++) {
                AttachmentThumbnail thumbnail = (AttachmentThumbnail) thumbnailConstructor.newInstance(i18n);
                when(thumbnailFactory.get()).thenReturn(thumbnail);
                saved.add(image(i));
                ReflectionTestUtils.invokeMethod(gallery, "addItemTile",
                        ReflectionTestUtils.<AttachmentThumbnail>invokeMethod(gallery, "buildThumbnail", image(i)));
                thumbnail.getChildren().forEach(child -> tileButtons.add((HasEnabled) child));
            }
            UploadButton uploadButton = field("uploadButton");
            UploadDropZone dropZone = field("dropZone");

            ReflectionTestUtils.invokeMethod(gallery, "updateUploadLimit");

            assertThat(tileButtons).hasSize(2 * AttachmentLimits.MAX_FILES).allMatch(HasEnabled::isEnabled);
            assertThat(uploadButton.isEnabled()).isFalse();
            assertThat(dropZone.getElement().getProperty("disabled", false)).isTrue();

            saved.removeLast();
            ReflectionTestUtils.invokeMethod(gallery, "updateUploadLimit");

            assertThat(tileButtons).allMatch(HasEnabled::isEnabled);
            assertThat(uploadButton.isEnabled()).isTrue();
            assertThat(dropZone.getElement().getProperty("disabled", false)).isFalse();

            // Control: the tiles sit inside the drop zone, so a server-side disable would reach them
            dropZone.setEnabled(false);
            assertThat(tileButtons).noneMatch(HasEnabled::isEnabled);
        } finally {
            UI.setCurrent(null);
            // Vaadin holds the current UI only weakly; this keeps it reachable until here.
            Reference.reachabilityFence(ui);
        }
    }

    @Test
    void onAllFinished_clearsTheFileListAndReappliesTheLimitOnlyWhenNothingIsUploading() {
        UploadManager manager = mockUploadControls();
        when(manager.isUploading()).thenReturn(true);

        gallery.onAllFinished();
        verify(manager, never()).clearFileList();
        verify(manager, never()).setMaxFiles(anyInt());

        when(manager.isUploading()).thenReturn(false);
        gallery.onAllFinished();
        verify(manager).clearFileList();
        verify(manager).setMaxFiles(AttachmentLimits.MAX_FILES);
    }

    @Test
    void onFileRejected_notifiesWithTheKeyOfTheReason() {
        gallery.onFileRejected(UploadManager.FileRejectionReason.TOO_MANY_FILES);
        gallery.onFileRejected(UploadManager.FileRejectionReason.FILE_TOO_LARGE);
        gallery.onFileRejected(UploadManager.FileRejectionReason.INCORRECT_FILE_TYPE);
        gallery.onFileRejected(UploadManager.FileRejectionReason.UNKNOWN);

        var inOrder = inOrder(notificationService);
        inOrder.verify(notificationService).error(I18nKey.ATTACHMENT_GALLERY_MAX_ITEMS);
        inOrder.verify(notificationService).error(I18nKey.ATTACHMENT_GALLERY_FILE_TOO_LARGE);
        inOrder.verify(notificationService).error(I18nKey.ATTACHMENT_GALLERY_FILE_TYPE);
        inOrder.verify(notificationService).error(I18nKey.ATTACHMENT_GALLERY_UPLOAD_ERROR);
    }

    @Test
    void deletingTheLastItemInEditMode_showsTheEmptyStateAndKeepsOnlyTheAddTile() {
        ReflectionTestUtils.setField(gallery, "editMode", true);
        ListItem addTile = new ListItem();
        ReflectionTestUtils.setField(gallery, "addTile", addTile);
        UnorderedList row = field("thumbnailsRow");
        row.add(addTile);
        AttachmentItemDto only = new AttachmentItemDto(1L, "https://img.test/a.png", "a.png", "image/png");
        AttachmentThumbnail thumbnail = mock(AttachmentThumbnail.class, RETURNS_SELF);
        when(thumbnailFactory.get()).thenReturn(thumbnail);
        List<AttachmentItemDto> saved = field("currentAttachments");
        saved.add(only);
        ReflectionTestUtils.invokeMethod(gallery, "buildThumbnail", only);
        ArgumentCaptor<Runnable> onDelete = ArgumentCaptor.forClass(Runnable.class);
        verify(thumbnail).configureForEdit(eq(only), any(Runnable.class), onDelete.capture());
        com.vaadin.flow.component.Component emptyState = field("emptyState");
        emptyState.setVisible(false);

        onDelete.getValue().run();

        assertThat(emptyState.isVisible()).isTrue();
        assertThat(row.getChildren().toList()).containsExactly(addTile);
    }
}
