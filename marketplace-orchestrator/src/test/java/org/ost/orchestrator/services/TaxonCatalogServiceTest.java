package org.ost.orchestrator.services;

import java.util.Set;
import java.util.Optional;
import java.util.Locale;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.PageRequest;
import org.ost.orchestrator.exception.AccessDeniedException;
import org.ost.platform.taxon.dto.TaxonFilterDto;
import org.ost.platform.taxon.dto.TaxonTranslationDto;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InOrder;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.ost.platform.core.ComponentFactory;
import org.ost.platform.taxon.model.TaxonType;
import org.ost.platform.taxon.spi.TaxonPort;

import java.util.Map;
import java.util.function.Consumer;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * {@link TaxonCatalogService}'s write methods (create/update/softDelete/restore) have no
 * per-entry ownership concept -- privileged-only (admin or moderator), enforced via
 * {@link AuthorizationService#requireIsPrivileged}.
 */
@ExtendWith(MockitoExtension.class)
class TaxonCatalogServiceTest {

    private static final Long ACTOR_ID = 10L;

    @Mock private ComponentFactory<TaxonPort> taxonPortFactory;
    @Mock private TaxonPort taxonPort;
    @Mock private AuthorizationService authorizationService;

    private TaxonCatalogService service;

    @BeforeEach
    void setUp() {
        service = new TaxonCatalogService(taxonPortFactory, authorizationService);
        lenient().when(taxonPortFactory.get()).thenReturn(taxonPort);
        lenient().doAnswer(inv -> {
            Consumer<TaxonPort> consumer = inv.getArgument(0);
            consumer.accept(taxonPort);
            return null;
        }).when(taxonPortFactory).ifAvailable(any());
    }

    @Test
    void create_checksAuthorizationBeforeCreating() {
        when(taxonPort.create(TaxonType.CATEGORY, Map.of(), ACTOR_ID)).thenReturn(1L);

        Long id = service.create(TaxonType.CATEGORY, Map.of(), ACTOR_ID);

        assertThat(id).isEqualTo(1L);
        InOrder order = inOrder(authorizationService, taxonPort);
        order.verify(authorizationService).requireIsPrivileged(ACTOR_ID);
        order.verify(taxonPort).create(TaxonType.CATEGORY, Map.of(), ACTOR_ID);
    }

    @Test
    void create_deniedByAuthorization_throwsAndNeverCreates() {
        doThrow(new AccessDeniedException("denied")).when(authorizationService).requireIsPrivileged(ACTOR_ID);

        assertThatThrownBy(() -> service.create(TaxonType.CATEGORY, Map.of(), ACTOR_ID))
                .isInstanceOf(AccessDeniedException.class);
        verify(taxonPort, never()).create(any(), any(), any());
    }

    @Test
    void create_nameWithSpacesAtTheEnds_passesAStrippedNameAndAnUnchangedDescriptionToThePort() {
        Map<Locale, TaxonTranslationDto> translations = Map.of(
                Locale.ENGLISH, TaxonTranslationDto.builder().locale("en")
                        .name("  Name EN  ").description("  Description EN  ").build(),
                Locale.forLanguageTag("uk"), TaxonTranslationDto.builder().locale("uk")
                        .name("  Назва UK  ").description("  Опис UK  ").build());
        ArgumentCaptor<Map<Locale, TaxonTranslationDto>> captor = ArgumentCaptor.forClass(Map.class);

        service.create(TaxonType.CATEGORY, translations, ACTOR_ID);

        verify(taxonPort).create(eq(TaxonType.CATEGORY), captor.capture(), eq(ACTOR_ID));
        Map<Locale, TaxonTranslationDto> sent = captor.getValue();
        assertThat(sent.get(Locale.ENGLISH).getName()).isEqualTo("Name EN");
        assertThat(sent.get(Locale.forLanguageTag("uk")).getName()).isEqualTo("Назва UK");
        assertThat(sent.get(Locale.ENGLISH).getDescription()).isEqualTo("  Description EN  ");
        assertThat(sent.get(Locale.forLanguageTag("uk")).getDescription()).isEqualTo("  Опис UK  ");
    }

    @Test
    void update_checksAuthorizationBeforeUpdating() {
        service.update(1L, Map.of(), ACTOR_ID, 5L);

        InOrder order = inOrder(authorizationService, taxonPort);
        order.verify(authorizationService).requireIsPrivileged(ACTOR_ID);
        order.verify(taxonPort).update(1L, Map.of(), ACTOR_ID, 5L);
    }

    @Test
    void update_deniedByAuthorization_throwsAndNeverUpdates() {
        doThrow(new AccessDeniedException("denied")).when(authorizationService).requireIsPrivileged(ACTOR_ID);

        assertThatThrownBy(() -> service.update(1L, Map.of(), ACTOR_ID, 5L))
                .isInstanceOf(AccessDeniedException.class);
        verify(taxonPort, never()).update(any(), any(), any(), any());
    }

    @Test
    void update_nameWithSpacesAtTheEnds_passesAStrippedNameAndAnUnchangedDescriptionToThePort() {
        Map<Locale, TaxonTranslationDto> translations = Map.of(
                Locale.ENGLISH, TaxonTranslationDto.builder().locale("en")
                        .name("  Name EN  ").description("  Description EN  ").build(),
                Locale.forLanguageTag("uk"), TaxonTranslationDto.builder().locale("uk")
                        .name("  Назва UK  ").description("  Опис UK  ").build());
        ArgumentCaptor<Map<Locale, TaxonTranslationDto>> captor = ArgumentCaptor.forClass(Map.class);

        service.update(1L, translations, ACTOR_ID, 5L);

        verify(taxonPort).update(eq(1L), captor.capture(), eq(ACTOR_ID), eq(5L));
        Map<Locale, TaxonTranslationDto> sent = captor.getValue();
        assertThat(sent.get(Locale.ENGLISH).getName()).isEqualTo("Name EN");
        assertThat(sent.get(Locale.forLanguageTag("uk")).getName()).isEqualTo("Назва UK");
        assertThat(sent.get(Locale.ENGLISH).getDescription()).isEqualTo("  Description EN  ");
        assertThat(sent.get(Locale.forLanguageTag("uk")).getDescription()).isEqualTo("  Опис UK  ");
    }

    @Test
    void softDelete_checksAuthorizationBeforeDeleting() {
        service.softDelete(1L, ACTOR_ID, 5L);

        InOrder order = inOrder(authorizationService, taxonPort);
        order.verify(authorizationService).requireIsPrivileged(ACTOR_ID);
        order.verify(taxonPort).softDelete(1L, ACTOR_ID, 5L);
    }

    @Test
    void softDelete_deniedByAuthorization_throwsAndNeverDeletes() {
        doThrow(new AccessDeniedException("denied")).when(authorizationService).requireIsPrivileged(ACTOR_ID);

        assertThatThrownBy(() -> service.softDelete(1L, ACTOR_ID, 5L))
                .isInstanceOf(AccessDeniedException.class);
        verify(taxonPort, never()).softDelete(any(), any(), any());
    }

    @Test
    void restore_checksAuthorizationBeforeRestoring() {
        service.restore(1L, ACTOR_ID);

        InOrder order = inOrder(authorizationService, taxonPort);
        order.verify(authorizationService).requireIsPrivileged(ACTOR_ID);
        order.verify(taxonPort).restore(1L, ACTOR_ID);
    }

    @Test
    void restore_deniedByAuthorization_throwsAndNeverRestores() {
        doThrow(new AccessDeniedException("denied")).when(authorizationService).requireIsPrivileged(ACTOR_ID);

        assertThatThrownBy(() -> service.restore(1L, ACTOR_ID))
                .isInstanceOf(AccessDeniedException.class);
        verify(taxonPort, never()).restore(any(), any());
    }

    @Test
    void countByType_withoutTheTaxonStarter_isZero() {
        when(taxonPortFactory.findIfAvailable()).thenReturn(Optional.empty());

        assertThat(service.countByType(TaxonType.CITY, TaxonFilterDto.empty())).isZero();
        assertThat(service.getUsageCounts(Set.of(1L))).isEmpty();
    }

    @Test
    void getPageByType_asksThePortForExactlyThatPage() {
        TaxonFilterDto filter = TaxonFilterDto.builder().name("a").build();
        Pageable page = PageRequest.of(2, 20);
        when(taxonPortFactory.findIfAvailable()).thenReturn(Optional.of(taxonPort));

        service.getPageByType(TaxonType.CATEGORY, Locale.ENGLISH, filter, page);

        verify(taxonPort).getPageByType(TaxonType.CATEGORY, Locale.ENGLISH, filter, page);
    }
}
