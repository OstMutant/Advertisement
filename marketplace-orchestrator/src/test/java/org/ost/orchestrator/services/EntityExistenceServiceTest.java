package org.ost.orchestrator.services;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.ost.platform.advertisement.spi.AdvertisementPort;
import org.ost.platform.core.ComponentFactory;
import org.ost.platform.core.model.EntityType;
import org.ost.platform.feedback.spi.FeedbackPort;
import org.ost.platform.providerprofile.spi.ProviderProfilePort;
import org.ost.platform.taxon.spi.TaxonPort;
import org.ost.platform.user.spi.UserPort;

import java.util.Optional;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.when;

/** Every entity type is answered by its own domain port, and by nothing when that starter is absent. */
@ExtendWith(MockitoExtension.class)
class EntityExistenceServiceTest {

    private static final Set<Long> IDS = Set.of(1L, 2L, 3L);
    private static final Set<Long> EXISTING = Set.of(2L);

    @Mock private ComponentFactory<AdvertisementPort> advertisementPortFactory;
    @Mock private ComponentFactory<UserPort> userPortFactory;
    @Mock private ComponentFactory<TaxonPort> taxonPortFactory;
    @Mock private ComponentFactory<ProviderProfilePort> providerProfilePortFactory;
    @Mock private ComponentFactory<FeedbackPort> feedbackPortFactory;
    @Mock private AdvertisementPort advertisementPort;
    @Mock private UserPort userPort;
    @Mock private TaxonPort taxonPort;
    @Mock private ProviderProfilePort providerProfilePort;
    @Mock private FeedbackPort feedbackPort;

    private EntityExistenceService service() {
        return new EntityExistenceService(advertisementPortFactory, userPortFactory, taxonPortFactory, providerProfilePortFactory, feedbackPortFactory);
    }

    private void everyStarterPresent() {
        lenient().when(advertisementPortFactory.findIfAvailable()).thenReturn(Optional.of(advertisementPort));
        lenient().when(userPortFactory.findIfAvailable()).thenReturn(Optional.of(userPort));
        lenient().when(taxonPortFactory.findIfAvailable()).thenReturn(Optional.of(taxonPort));
        lenient().when(providerProfilePortFactory.findIfAvailable()).thenReturn(Optional.of(providerProfilePort));
        lenient().when(feedbackPortFactory.findIfAvailable()).thenReturn(Optional.of(feedbackPort));
        lenient().when(advertisementPort.findExistingIds(IDS)).thenReturn(EXISTING);
        lenient().when(userPort.findExistingIds(IDS)).thenReturn(EXISTING);
        lenient().when(taxonPort.findExistingIds(IDS)).thenReturn(EXISTING);
        lenient().when(providerProfilePort.findExistingIds(IDS)).thenReturn(EXISTING);
        lenient().when(feedbackPort.findExistingFeedbackIds(IDS)).thenReturn(EXISTING);
        lenient().when(feedbackPort.findExistingCommentIds(IDS)).thenReturn(EXISTING);
    }

    @ParameterizedTest
    @EnumSource(EntityType.class)
    void findExisting_everyStarterPresent_returnsWhatItsOwnPortAnswers(EntityType type) {
        everyStarterPresent();

        assertThat(service().findExisting(type, IDS)).isEqualTo(EXISTING);
    }

    @ParameterizedTest
    @EnumSource(EntityType.class)
    void findExisting_starterOfTheTypeAbsent_returnsNothing(EntityType type) {
        lenient().when(advertisementPortFactory.findIfAvailable()).thenReturn(Optional.empty());
        lenient().when(userPortFactory.findIfAvailable()).thenReturn(Optional.empty());
        lenient().when(taxonPortFactory.findIfAvailable()).thenReturn(Optional.empty());
        lenient().when(providerProfilePortFactory.findIfAvailable()).thenReturn(Optional.empty());
        lenient().when(feedbackPortFactory.findIfAvailable()).thenReturn(Optional.empty());

        assertThat(service().findExisting(type, IDS)).isEmpty();
    }

    @Test
    void findExisting_feedbackAndReplyAreAskedSeparately() {
        everyStarterPresent();
        when(feedbackPort.findExistingFeedbackIds(IDS)).thenReturn(Set.of(1L));
        when(feedbackPort.findExistingCommentIds(IDS)).thenReturn(Set.of(3L));

        assertThat(service().findExisting(EntityType.FEEDBACK, IDS)).containsExactly(1L);
        assertThat(service().findExisting(EntityType.FEEDBACK_COMMENT, IDS)).containsExactly(3L);
    }
}
