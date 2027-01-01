package org.ost.orchestrator.services;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.ost.orchestrator.cache.PublicContentCacheInvalidator;
import org.ost.orchestrator.exception.AccessDeniedException;
import org.ost.platform.audit.api.AuditableSnapshot;
import org.ost.platform.audit.spi.AuditPort;
import org.ost.platform.contact.dto.ContactInfoDto;
import org.ost.platform.core.ComponentFactory;
import org.ost.platform.core.model.EntityType;
import org.ost.platform.providerprofile.dto.ProviderProfileDto;
import org.ost.platform.providerprofile.dto.ProviderProfileSaveDto;
import org.ost.platform.providerprofile.dto.ProviderProfileSnapshotDto;
import org.ost.platform.providerprofile.model.ProviderKind;
import org.ost.platform.providerprofile.spi.ProviderProfilePort;
import org.ost.platform.core.StaleWriteException;
import org.springframework.transaction.TransactionStatus;
import org.springframework.transaction.support.TransactionCallback;
import org.springframework.transaction.support.TransactionTemplate;

import java.util.Locale;
import java.util.Optional;
import java.util.Set;
import java.util.function.Consumer;
import org.ost.platform.core.model.EntityRef;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.*;

/** Unit tests for {@link ProviderProfileSaveService} save and delete: audit capture, creation channel, contact upsert, SUPPORT privilege, authorization, stale writes. */
@ExtendWith(MockitoExtension.class)
class ProviderProfileSaveServiceTest {

    private static final Long ACTOR_ID = 10L;

    @Mock private TransactionTemplate tx;
    @Mock private ComponentFactory<ProviderProfilePort> providerProfilePortFactory;
    @Mock private ComponentFactory<AuditPort> auditPortFactory;
    @Mock private ProviderProfilePort providerProfilePort;
    @Mock private AuditPort auditPort;
    @Mock private TaxonAssignmentWriteService taxonAssignmentWriteService;
    @Mock private ContactAccessService contactAccessService;
    @Mock private FeedbackAccessService feedbackAccessService;
    @Mock private ProviderProfileDisplayEnrichmentService displayEnrichmentService;
    @Mock private CurrentLocaleService currentLocaleService;
    @Mock private AuthorizationService authorizationService;
    @Mock private PromotionRefreshService promotionRefreshService;
    @Mock private CreationChannelService creationChannelService;
    @Mock private AssistantWriteLimits assistantWriteLimits;
    @Mock private PublicContentCacheInvalidator publicContentCacheInvalidator;

    private ProviderProfileSaveService service;

    @BeforeEach
    void setUp() {
        service = new ProviderProfileSaveService(tx, providerProfilePortFactory, auditPortFactory,
                taxonAssignmentWriteService, contactAccessService, feedbackAccessService, displayEnrichmentService, currentLocaleService, authorizationService, promotionRefreshService,
                creationChannelService, assistantWriteLimits, publicContentCacheInvalidator);
        lenient().when(tx.execute(this.<Long>callback())).thenAnswer(inv -> {
            TransactionCallback<Long> callback = inv.getArgument(0);
            return callback.doInTransaction(mock(TransactionStatus.class));
        });
        lenient().doAnswer(inv -> {
            Consumer<TransactionStatus> callback = inv.getArgument(0);
            callback.accept(mock(TransactionStatus.class));
            return null;
        }).when(tx).executeWithoutResult(any());
        lenient().when(providerProfilePortFactory.get()).thenReturn(providerProfilePort);
        lenient().when(currentLocaleService.getCurrentLocale()).thenReturn(Locale.ENGLISH);
        lenient().when(displayEnrichmentService.enrichWithCategoryAndCity(any(), any()))
                .thenAnswer(inv -> inv.getArgument(0));
        lenient().when(contactAccessService.find(any(), any())).thenReturn(Optional.empty());
    }

    @SuppressWarnings("unchecked")
    private <T> TransactionCallback<T> callback() {
        return any(TransactionCallback.class);
    }

    private static <T> void stubAvailable(ComponentFactory<T> factory, T component) {
        lenient().when(factory.findIfAvailable()).thenReturn(Optional.of(component));
        lenient().doAnswer(inv -> {
            Consumer<T> consumer = inv.getArgument(0);
            consumer.accept(component);
            return null;
        }).when(factory).ifAvailable(any());
    }

    @Test
    void save_newProfile_capturesCreationNotUpdate() {
        ProviderProfileSaveDto dto = new ProviderProfileSaveDto(null, ProviderKind.MASTER, "About", Set.of(1L, 2L), 5L, null, null, null, null);
        when(providerProfilePort.save(dto, ACTOR_ID, ACTOR_ID, false)).thenReturn(100L);
        when(providerProfilePort.findById(100L)).thenReturn(Optional.of(
                ProviderProfileDto.builder().id(100L).kind(ProviderKind.MASTER).about("About")
                        .categoryIds(Set.of(1L, 2L)).cityTaxonId(5L).build()));
        stubAvailable(auditPortFactory, auditPort);

        Long id = service.save(dto, ACTOR_ID, ACTOR_ID);

        assertThat(id).isEqualTo(100L);
        ArgumentCaptor<AuditableSnapshot> afterCaptor = ArgumentCaptor.forClass(AuditableSnapshot.class);
        verify(auditPort).captureCreation(eq(100L), afterCaptor.capture(), eq(ACTOR_ID));
        verify(auditPort, never()).captureUpdate(any(), any(), any());
        ProviderProfileSnapshotDto after = (ProviderProfileSnapshotDto) afterCaptor.getValue();
        assertThat(after.about()).isEqualTo("About");
        assertThat(after.categoryIds()).containsExactly(1L, 2L);
        verify(taxonAssignmentWriteService).replace(EntityType.PROVIDER_PROFILE, 100L, Set.of(1L, 2L), 5L);
        verify(publicContentCacheInvalidator).changed(new EntityRef(EntityType.PROVIDER_PROFILE, 100L));
    }

    @Test
    void save_newProfile_recordsItsCreationChannel() {
        ProviderProfileSaveDto dto = new ProviderProfileSaveDto(null, ProviderKind.MASTER, "About", Set.of(), null, null, null, null, null);
        when(providerProfilePort.save(dto, ACTOR_ID, ACTOR_ID, false)).thenReturn(100L);
        when(providerProfilePort.findById(100L)).thenReturn(Optional.of(
                ProviderProfileDto.builder().id(100L).kind(ProviderKind.MASTER).about("About").build()));
        stubAvailable(auditPortFactory, auditPort);

        service.save(dto, ACTOR_ID, ACTOR_ID);

        verify(creationChannelService).recordProviderProfile(100L);
    }

    @Test
    void save_newProfile_countsTheCreationOfThePass() {
        ProviderProfileSaveDto dto = new ProviderProfileSaveDto(null, ProviderKind.MASTER, "About", Set.of(), null, null, null, null, null);
        when(providerProfilePort.save(dto, ACTOR_ID, ACTOR_ID, false)).thenReturn(100L);
        when(providerProfilePort.findById(100L)).thenReturn(Optional.of(
                ProviderProfileDto.builder().id(100L).kind(ProviderKind.MASTER).about("About").build()));
        stubAvailable(auditPortFactory, auditPort);

        service.save(dto, ACTOR_ID, ACTOR_ID);

        verify(assistantWriteLimits).countProfileCreation(ACTOR_ID);
    }

    @Test
    void save_existingProfile_neverCountsACreation() {
        Long profileId = 42L;
        ProviderProfileSaveDto dto = new ProviderProfileSaveDto(profileId, ProviderKind.SHOP, "New about", Set.of(), null, null, null, null, 1L);
        ProviderProfileDto before = ProviderProfileDto.builder().id(profileId).kind(ProviderKind.MASTER).about("Old about").build();
        when(providerProfilePort.findById(profileId)).thenReturn(Optional.of(before), Optional.of(before));
        when(providerProfilePort.save(dto, ACTOR_ID, ACTOR_ID, false)).thenReturn(profileId);
        stubAvailable(auditPortFactory, auditPort);

        service.save(dto, ACTOR_ID, ACTOR_ID);

        verify(assistantWriteLimits, never()).countProfileCreation(any());
    }

    @Test
    void save_existingProfile_neverRecordsCreationChannel() {
        Long profileId = 42L;
        ProviderProfileSaveDto dto = new ProviderProfileSaveDto(profileId, ProviderKind.SHOP, "New about", Set.of(), null, null, null, null, 1L);
        ProviderProfileDto before = ProviderProfileDto.builder().id(profileId).kind(ProviderKind.MASTER).about("Old about").build();
        when(providerProfilePort.findById(profileId)).thenReturn(Optional.of(before), Optional.of(before));
        when(providerProfilePort.save(dto, ACTOR_ID, ACTOR_ID, false)).thenReturn(profileId);
        stubAvailable(auditPortFactory, auditPort);

        service.save(dto, ACTOR_ID, ACTOR_ID);

        verifyNoInteractions(creationChannelService);
    }

    @Test
    void save_existingProfile_capturesUpdateWithAfter() {
        Long profileId = 42L;
        ProviderProfileSaveDto dto = new ProviderProfileSaveDto(profileId, ProviderKind.SHOP, "New about", Set.of(3L), 7L, null, null, null, 1L);
        ProviderProfileDto before = ProviderProfileDto.builder().id(profileId).kind(ProviderKind.MASTER).about("Old about").build();
        ProviderProfileDto after = ProviderProfileDto.builder().id(profileId).kind(ProviderKind.SHOP).about("New about")
                .categoryIds(Set.of(3L)).cityTaxonId(7L).build();

        when(providerProfilePort.findById(profileId)).thenReturn(Optional.of(before), Optional.of(after));
        when(providerProfilePort.save(dto, ACTOR_ID, ACTOR_ID, false)).thenReturn(profileId);
        stubAvailable(auditPortFactory, auditPort);

        Long id = service.save(dto, ACTOR_ID, ACTOR_ID);

        assertThat(id).isEqualTo(profileId);
        ArgumentCaptor<AuditableSnapshot> afterCaptor = ArgumentCaptor.forClass(AuditableSnapshot.class);
        verify(auditPort).captureUpdate(eq(profileId), afterCaptor.capture(), eq(ACTOR_ID));
        verify(auditPort, never()).captureCreation(any(), any(), any());
        assertThat(((ProviderProfileSnapshotDto) afterCaptor.getValue()).about()).isEqualTo("New about");
    }

    @Test
    void save_withContactFieldsAndNoExistingContact_upsertsAsNewRowAndIncludesInAfterSnapshot() {
        ProviderProfileSaveDto dto = new ProviderProfileSaveDto(null, ProviderKind.MASTER, "About", Set.of(), null,
                "+380501234567", "electro_master", null, null);
        when(providerProfilePort.save(dto, ACTOR_ID, ACTOR_ID, false)).thenReturn(100L);
        when(providerProfilePort.findById(100L)).thenReturn(Optional.of(
                ProviderProfileDto.builder().id(100L).kind(ProviderKind.MASTER).about("About").build()));
        when(contactAccessService.save(any())).thenReturn(new ContactInfoDto(
                1L, EntityType.PROVIDER_PROFILE, 100L, "+380501234567", "electro_master", null, null, 0L));
        stubAvailable(auditPortFactory, auditPort);

        service.save(dto, ACTOR_ID, ACTOR_ID);

        ArgumentCaptor<ContactInfoDto> contactCaptor = ArgumentCaptor.forClass(ContactInfoDto.class);
        verify(contactAccessService).save(contactCaptor.capture());
        assertThat(contactCaptor.getValue().id()).isNull();
        assertThat(contactCaptor.getValue().phone()).isEqualTo("+380501234567");
        ArgumentCaptor<AuditableSnapshot> afterCaptor = ArgumentCaptor.forClass(AuditableSnapshot.class);
        verify(auditPort).captureCreation(eq(100L), afterCaptor.capture(), eq(ACTOR_ID));
        ProviderProfileSnapshotDto after = (ProviderProfileSnapshotDto) afterCaptor.getValue();
        assertThat(after.phone()).isEqualTo("+380501234567");
        assertThat(after.telegram()).isEqualTo("electro_master");
    }

    @Test
    void save_noContactFieldsAndNoExistingContact_neverCallsContactSave() {
        ProviderProfileSaveDto dto = new ProviderProfileSaveDto(null, ProviderKind.MASTER, "About", Set.of(), null,
                null, null, null, null);
        when(providerProfilePort.save(dto, ACTOR_ID, ACTOR_ID, false)).thenReturn(100L);
        when(providerProfilePort.findById(100L)).thenReturn(Optional.of(
                ProviderProfileDto.builder().id(100L).kind(ProviderKind.MASTER).about("About").build()));
        stubAvailable(auditPortFactory, auditPort);

        service.save(dto, ACTOR_ID, ACTOR_ID);

        verify(contactAccessService, never()).save(any());
    }

    @Test
    void save_existingContact_upsertsWithExistingIdAndVersion() {
        Long profileId = 42L;
        ProviderProfileSaveDto dto = new ProviderProfileSaveDto(profileId, ProviderKind.SHOP, "New about", Set.of(), null,
                "+380509999999", null, null, 1L);
        when(providerProfilePort.findById(profileId)).thenReturn(
                Optional.of(ProviderProfileDto.builder().id(profileId).kind(ProviderKind.MASTER).about("Old about").build()),
                Optional.of(ProviderProfileDto.builder().id(profileId).kind(ProviderKind.SHOP).about("New about").build()));
        when(providerProfilePort.save(dto, ACTOR_ID, ACTOR_ID, false)).thenReturn(profileId);
        when(contactAccessService.find(EntityType.PROVIDER_PROFILE, profileId)).thenReturn(Optional.of(
                new ContactInfoDto(7L, EntityType.PROVIDER_PROFILE, profileId, "+380501111111", null, null, null, 3L)));
        stubAvailable(auditPortFactory, auditPort);

        service.save(dto, ACTOR_ID, ACTOR_ID);

        ArgumentCaptor<ContactInfoDto> contactCaptor = ArgumentCaptor.forClass(ContactInfoDto.class);
        verify(contactAccessService).save(contactCaptor.capture());
        assertThat(contactCaptor.getValue().id()).isEqualTo(7L);
        assertThat(contactCaptor.getValue().version()).isEqualTo(3L);
        assertThat(contactCaptor.getValue().phone()).isEqualTo("+380509999999");
    }

    @Test
    void save_existingProfileConcurrentlyDeleted_throwsOptimisticLockingFailure() {
        Long profileId = 42L;
        ProviderProfileSaveDto dto = new ProviderProfileSaveDto(profileId, ProviderKind.SHOP, "New about", Set.of(), null, null, null, null, 1L);

        when(providerProfilePort.findById(profileId)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.save(dto, ACTOR_ID, ACTOR_ID))
                .isInstanceOf(StaleWriteException.class);
        verify(providerProfilePort, never()).save(any(), any(), any(), anyBoolean());
    }

    @Test
    void save_optionalAuditPortAbsent_completesWithoutException() {
        ProviderProfileSaveDto dto = new ProviderProfileSaveDto(null, ProviderKind.MASTER, "About", null, null, null, null, null, null);
        when(providerProfilePort.save(dto, ACTOR_ID, ACTOR_ID, false)).thenReturn(1L);
        when(providerProfilePort.findById(1L)).thenReturn(Optional.of(
                ProviderProfileDto.builder().id(1L).kind(ProviderKind.MASTER).about("About").build()));
        // auditPortFactory left unstubbed -- ObjectProvider-absent shape.

        Long id = service.save(dto, ACTOR_ID, ACTOR_ID);

        assertThat(id).isEqualTo(1L);
    }

    @Test
    void save_supportKindByPrivilegedActor_passesPrivilegedFlagThrough() {
        ProviderProfileSaveDto dto = new ProviderProfileSaveDto(null, ProviderKind.SUPPORT, "About", null, null, null, null, null, null);
        when(authorizationService.isPrivileged(ACTOR_ID)).thenReturn(true);
        when(providerProfilePort.save(dto, ACTOR_ID, ACTOR_ID, true)).thenReturn(1L);
        when(providerProfilePort.findById(1L)).thenReturn(Optional.of(
                ProviderProfileDto.builder().id(1L).kind(ProviderKind.SUPPORT).about("About").build()));
        stubAvailable(auditPortFactory, auditPort);

        service.save(dto, ACTOR_ID, ACTOR_ID);

        verify(providerProfilePort).save(dto, ACTOR_ID, ACTOR_ID, true);
    }

    @Test
    void save_deniedByAuthorization_throwsAndNeverSaves() {
        Long targetUserId = 77L;
        ProviderProfileSaveDto dto = new ProviderProfileSaveDto(null, ProviderKind.MASTER, "About", null, null, null, null, null, null);
        doThrow(new AccessDeniedException("denied")).when(authorizationService).requireCanEditAccount(ACTOR_ID, targetUserId);

        assertThatThrownBy(() -> service.save(dto, targetUserId, ACTOR_ID))
                .isInstanceOf(AccessDeniedException.class);
        verify(providerProfilePort, never()).save(any(), any(), any(), anyBoolean());
        verify(publicContentCacheInvalidator, never()).changed(any());
    }

    @Test
    void save_editChecksTheRealOwner_notTheNamedTarget() {
        Long profileId = 42L;
        ProviderProfileSaveDto dto = new ProviderProfileSaveDto(profileId, ProviderKind.SHOP, "New about", Set.of(), null, null, null, null, 1L);
        when(providerProfilePort.findById(profileId)).thenReturn(Optional.of(
                ProviderProfileDto.builder().id(profileId).actorId(40L).kind(ProviderKind.MASTER).about("Old about").build()));
        doThrow(new AccessDeniedException("denied")).when(authorizationService).requireCanEditAccount(50L, 40L);

        assertThatThrownBy(() -> service.save(dto, 50L, 50L))
                .isInstanceOf(AccessDeniedException.class);
        verify(providerProfilePort, never()).save(any(), any(), any(), anyBoolean());
    }

    @Test
    void save_createChecksTheNamedTarget() {
        ProviderProfileSaveDto dto = new ProviderProfileSaveDto(null, ProviderKind.MASTER, "About", null, null, null, null, null, null);
        when(providerProfilePort.save(dto, 50L, 50L, false)).thenReturn(100L);
        when(providerProfilePort.findById(100L)).thenReturn(Optional.of(
                ProviderProfileDto.builder().id(100L).kind(ProviderKind.MASTER).about("About").build()));
        stubAvailable(auditPortFactory, auditPort);

        service.save(dto, 50L, 50L);

        verify(authorizationService).requireCanEditAccount(50L, 50L);
    }

    @Test
    void isAvailable_delegatesToPortFactory() {
        when(providerProfilePortFactory.findIfAvailable()).thenReturn(Optional.of(providerProfilePort));
        assertThat(service.isAvailable()).isTrue();

        when(providerProfilePortFactory.findIfAvailable()).thenReturn(Optional.empty());
        assertThat(service.isAvailable()).isFalse();
    }

    @Test
    void delete_existingProfile_capturesDeletionWithSnapshotReadBeforeDeleting() {
        Long profileId = 42L;
        Long version = 5L;
        when(providerProfilePort.findById(profileId)).thenReturn(Optional.of(
                ProviderProfileDto.builder().id(profileId).kind(ProviderKind.MASTER).about("Deleted about").build()));
        stubAvailable(auditPortFactory, auditPort);

        service.delete(profileId, ACTOR_ID, version);

        verify(providerProfilePort).delete(profileId, version);
        verify(taxonAssignmentWriteService).clear(EntityType.PROVIDER_PROFILE, profileId);
        verify(contactAccessService).delete(EntityType.PROVIDER_PROFILE, profileId);
        verify(feedbackAccessService).deleteByEntity(EntityType.PROVIDER_PROFILE, profileId);
        verify(promotionRefreshService).entityRemoved(EntityType.PROVIDER_PROFILE, profileId);
        ArgumentCaptor<AuditableSnapshot> snapshotCaptor = ArgumentCaptor.forClass(AuditableSnapshot.class);
        verify(auditPort).captureDeletion(eq(profileId), snapshotCaptor.capture(), eq(ACTOR_ID));
        assertThat(((ProviderProfileSnapshotDto) snapshotCaptor.getValue()).about()).isEqualTo("Deleted about");
        verify(publicContentCacheInvalidator).changed(new EntityRef(EntityType.PROVIDER_PROFILE, profileId));
    }

    @Test
    void delete_existingProfile_countsTheDeletionOfThePass() {
        Long profileId = 42L;
        when(providerProfilePort.findById(profileId)).thenReturn(Optional.of(
                ProviderProfileDto.builder().id(profileId).kind(ProviderKind.MASTER).about("About").build()));
        stubAvailable(auditPortFactory, auditPort);

        service.delete(profileId, ACTOR_ID, 1L);

        verify(assistantWriteLimits).countProfileDeletion(ACTOR_ID);
    }

    @Test
    void delete_deniedByAuthorization_throwsAndNeverDeletes() {
        Long profileId = 42L;
        when(providerProfilePort.findById(profileId)).thenReturn(Optional.of(
                ProviderProfileDto.builder().id(profileId).actorId(99L).kind(ProviderKind.MASTER).about("About").build()));
        doThrow(new AccessDeniedException("denied")).when(authorizationService).requireCanEditAccount(ACTOR_ID, 99L);

        assertThatThrownBy(() -> service.delete(profileId, ACTOR_ID, 5L))
                .isInstanceOf(AccessDeniedException.class);
        verify(providerProfilePort, never()).delete(any(), any());
        verify(taxonAssignmentWriteService, never()).clear(any(), any());
        verify(feedbackAccessService, never()).deleteByEntity(any(), any());
    }

    @Test
    void delete_nonExistentProfile_stillCallsPortButNeverCascadesOrCapturesDeletion() {
        Long profileId = 99L;
        when(providerProfilePort.findById(profileId)).thenReturn(Optional.empty());
        stubAvailable(auditPortFactory, auditPort);

        service.delete(profileId, ACTOR_ID, null);

        verify(providerProfilePort).delete(profileId, null);
        verify(taxonAssignmentWriteService, never()).clear(any(), any());
        verify(auditPort, never()).captureDeletion(any(), any(), any());
    }

    @Test
    void delete_optionalAuditPortAbsent_completesWithoutException() {
        Long profileId = 42L;
        when(providerProfilePort.findById(profileId)).thenReturn(Optional.of(
                ProviderProfileDto.builder().id(profileId).kind(ProviderKind.MASTER).about("About").build()));
        // auditPortFactory left unstubbed -- ObjectProvider-absent shape.

        service.delete(profileId, ACTOR_ID, 1L);

        verify(providerProfilePort).delete(profileId, 1L);
    }
}
