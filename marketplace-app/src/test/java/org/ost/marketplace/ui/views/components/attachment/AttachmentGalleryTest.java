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
import org.ost.marketplace.ui.core.UiComponentFactory;
import org.ost.orchestrator.services.AttachmentMediaService;
import org.ost.platform.attachment.dto.AttachmentItemDto;
import org.ost.platform.attachment.dto.TempAttachmentDto;
import org.ost.platform.core.ComponentFactory;
import org.ost.platform.core.model.EntityType;
import org.springframework.test.util.ReflectionTestUtils;

import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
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
    @Mock private UiComponentFactory<AttachmentLightbox, AttachmentLightbox.Parameters> lightboxFactory;
    @Mock private NotificationService notificationService;

    private AttachmentGallery gallery;

    @BeforeEach
    void setUp() throws Exception {
        var constructor = AttachmentGallery.class.getDeclaredConstructors()[0];
        constructor.setAccessible(true);
        gallery = (AttachmentGallery) constructor.newInstance(attachmentMediaService, i18n, thumbnailFactory, lightboxFactory, notificationService);
        ReflectionTestUtils.invokeMethod(gallery, "init");
        ReflectionTestUtils.setField(gallery, "entityType", EntityType.ADVERTISEMENT);
        ReflectionTestUtils.setField(gallery, "entityId", AD_ID);
        lenient().when(attachmentMediaService.getLatestSnapshotId(EntityType.ADVERTISEMENT, AD_ID)).thenReturn(NEW_SNAPSHOT_ID);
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
}
