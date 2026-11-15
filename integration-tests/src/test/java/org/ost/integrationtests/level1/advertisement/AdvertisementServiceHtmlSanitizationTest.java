package org.ost.integrationtests.level1.advertisement;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.ost.advertisement.entity.Advertisement;
import org.ost.advertisement.repository.AdvertisementRepository;
import org.ost.advertisement.services.AdvertisementService;
import org.ost.integrationtests.support.AdvertisementServiceTestSupport;
import org.ost.platform.advertisement.dto.AdvertisementSaveDto;
import org.ost.platform.advertisement.model.AdKind;
import org.ost.platform.core.ComponentFactory;
import org.ost.platform.taxon.spi.TaxonPort;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.when;

/** Covers the HTML sanitization policy and both description length limits of {@link AdvertisementService#save}, with a mocked repository. */
@ExtendWith(MockitoExtension.class)
class AdvertisementServiceHtmlSanitizationTest {

    @Mock
    private AdvertisementRepository repository;
    @Mock
    private ComponentFactory<TaxonPort> taxonPortFactory;

    private AdvertisementService newService() {
        return AdvertisementServiceTestSupport.newService(repository, taxonPortFactory);
    }

    @Test
    void save_stripsDisallowedTags_keepsAllowedFormatting() {
        AdvertisementService service = newService();
        ArgumentCaptor<Advertisement> captor = ArgumentCaptor.forClass(Advertisement.class);
        when(repository.save(captor.capture()))
                .thenReturn(Advertisement.builder().id(1L).build());

        AdvertisementSaveDto dto = new AdvertisementSaveDto(
                null, "Title", "<script>alert(1)</script><b>Bold</b>", AdKind.OFFER, null, null, null);

        service.save(dto);

        assertThat(captor.getValue().getDescription())
                .doesNotContain("<script>")
                .contains("<b>Bold</b>");
    }

    @Test
    void save_descriptionExceedsVisibleTextMaxLength_throws() {
        AdvertisementService service = newService();
        String tooLong = "a".repeat(AdvertisementSaveDto.DESCRIPTION_MAX_LENGTH + 1);
        AdvertisementSaveDto dto = new AdvertisementSaveDto(null, "Title", tooLong, AdKind.OFFER, null, null, null);

        assertThatThrownBy(() -> service.save(dto))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("exceeds maximum length");
    }

    @Test
    void save_descriptionAtVisibleTextMaxLength_succeeds() {
        AdvertisementService service = newService();
        ArgumentCaptor<Advertisement> captor = ArgumentCaptor.forClass(Advertisement.class);
        when(repository.save(captor.capture()))
                .thenReturn(Advertisement.builder().id(1L).build());
        String exactlyMax = "a".repeat(AdvertisementSaveDto.DESCRIPTION_MAX_LENGTH);
        AdvertisementSaveDto dto = new AdvertisementSaveDto(null, "Title", exactlyMax, AdKind.OFFER, null, null, null);

        service.save(dto);

        assertThat(captor.getValue().getDescription()).hasSize(AdvertisementSaveDto.DESCRIPTION_MAX_LENGTH);
    }

    @Test
    void save_htmlTagsDoNotCountTowardVisibleTextLength() {
        AdvertisementService service = newService();
        ArgumentCaptor<Advertisement> captor = ArgumentCaptor.forClass(Advertisement.class);
        when(repository.save(captor.capture()))
                .thenReturn(Advertisement.builder().id(1L).build());
        // Visible text is well under the limit; the HTML markup padding it out is not counted,
        // since validateDescriptionLength() measures Jsoup's parsed .text(), not raw HTML length.
        String visibleText = "a".repeat(AdvertisementSaveDto.DESCRIPTION_MAX_LENGTH - 10);
        String html = "<b>" + visibleText + "</b>" + "<i></i>".repeat(50);
        AdvertisementSaveDto dto = new AdvertisementSaveDto(null, "Title", html, AdKind.OFFER, null, null, null);

        service.save(dto);

        assertThat(captor.getValue().getDescription()).contains(visibleText);
    }
}
