package org.ost.integrationtests.level2.orchestrator;

import org.junit.jupiter.api.Test;
import org.ost.integrationtests.UserTestFixtures;
import org.ost.orchestrator.exception.AccessDeniedException;
import org.ost.orchestrator.services.AuthorizationService;
import org.ost.orchestrator.services.UserDeleteService;
import org.ost.orchestrator.services.UserProfileService;
import org.ost.platform.user.dto.UserProfileDto;
import org.ost.platform.user.model.Role;
import org.ost.platform.providerprofile.model.ProviderKind;
import org.ost.provider.entity.ProviderProfile;
import org.springframework.beans.factory.annotation.Autowired;

import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doNothing;
import static org.mockito.Mockito.doThrow;

/** Level 2: deleting a user is one all-or-nothing unit -- when the account delete fails after the provider profile was deleted, the profile is still there. */
class UserDeleteTransactionTest extends AbstractOrchestratorTransactionTest {

    @Autowired private UserDeleteService userDeleteService;
    @Autowired private AuthorizationService authorizationService;
    @Autowired private UserProfileService userProfileService;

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

    @Test
    void delete_ofAnAdministrator_removesEveryRightOfTheDeletedAccount() {
        Long deletedAdminId = adminId("Deleted Admin");
        Long otherAdminId = adminId("Other Admin");
        assertThat(authorizationService.isPrivileged(deletedAdminId)).isTrue();

        userDeleteService.delete(deletedAdminId, otherAdminId);

        assertThat(authorizationService.isPrivileged(deletedAdminId)).isFalse();
        assertThat(authorizationService.canEditAccount(deletedAdminId, otherAdminId)).isFalse();
        assertThatThrownBy(() -> userProfileService.save(new UserProfileDto(otherAdminId, "Renamed", Role.ADMIN, 0L), deletedAdminId))
                .isInstanceOf(AccessDeniedException.class);
    }

    private Long adminId(String name) {
        return UserTestFixtures.createTestUser(userRepository, name, name.toLowerCase().replace(' ', '-') + "-" + UUID.randomUUID() + "@example.com", Role.ADMIN).getId();
    }
}
