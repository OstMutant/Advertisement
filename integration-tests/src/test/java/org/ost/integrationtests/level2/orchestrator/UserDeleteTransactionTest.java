package org.ost.integrationtests.level2.orchestrator;

import org.junit.jupiter.api.Test;
import org.ost.orchestrator.services.UserDeleteService;
import org.ost.platform.providerprofile.model.ProviderKind;
import org.ost.provider.entity.ProviderProfile;
import org.springframework.beans.factory.annotation.Autowired;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doNothing;
import static org.mockito.Mockito.doThrow;

/** Level 2: deleting a user is one all-or-nothing unit -- when the account delete fails after the provider profile was deleted, the profile is still there. */
class UserDeleteTransactionTest extends AbstractOrchestratorTransactionTest {

    @Autowired private UserDeleteService userDeleteService;

    private Long newProfileOf(Long ownerId) {
        return providerProfileRepository.save(ProviderProfile.builder()
                .actorId(ownerId)
                .kind(ProviderKind.MASTER)
                .about("About")
                .build()).getId();
    }

    @Test
    void delete_whenTheAccountDeleteFails_theProviderProfileIsStillThere() {
        Long ownerId = newUser("Owner");
        Long profileId = newProfileOf(ownerId);
        // the first audit capture is the profile's, the second is the account's
        doNothing().doThrow(new IllegalStateException("audit down")).when(auditPort).captureDeletion(any(), any(), any());

        assertThatThrownBy(() -> userDeleteService.delete(ownerId, ownerId))
                .isInstanceOf(IllegalStateException.class)
                .hasMessage("audit down");

        assertThat(providerProfileSaveService.findById(profileId)).isPresent();
        assertThat(userRepository.findActiveById(ownerId)).isPresent();
    }

    @Test
    void delete_withNothingFailing_removesTheProfileAndTheAccount() {
        Long ownerId = newUser("Owner");
        Long profileId = newProfileOf(ownerId);

        userDeleteService.delete(ownerId, ownerId);

        assertThat(providerProfileSaveService.findById(profileId)).isEmpty();
        assertThat(userRepository.findActiveById(ownerId)).isEmpty();
    }
}
