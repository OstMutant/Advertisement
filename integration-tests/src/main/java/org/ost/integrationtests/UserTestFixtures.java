package org.ost.integrationtests;

import lombok.NonNull;
import org.ost.platform.user.model.Role;
import org.ost.user.entity.User;
import org.ost.user.repository.UserPreferencesRepository;
import org.ost.user.repository.UserRepository;

/** Creates user_information rows via the real User entity and UserRepository; the caller context must provide an AuditorAware of Long and the user starter. */
public final class UserTestFixtures {

    private UserTestFixtures() {
    }

    /**
     * Inserts a new user with the given name/email and role {@link Role#USER}, returning the
     * saved entity (with its generated {@code id} — the value to use for FK-dependent columns
     * like {@code advertisement.created_by}).
     */
    public static User createTestUser(@NonNull UserRepository userRepository, @NonNull String name, @NonNull String email) {
        return createTestUser(userRepository, name, email, Role.USER);
    }

    /** Same as {@link #createTestUser(UserRepository, String, String)}, with an explicit role instead of the {@link Role#USER} default. */
    public static User createTestUser(@NonNull UserRepository userRepository, @NonNull String name, @NonNull String email, @NonNull Role role) {
        User user = User.builder()
                .name(name)
                .email(email)
                .role(role)
                .build();
        return userRepository.save(user);
    }

    /** Same as {@link #createTestUser}, also creating the matching {@code user_preferences} row (mirrors production registration). */
    public static User createTestUserWithPreferences(@NonNull UserRepository userRepository,
            @NonNull UserPreferencesRepository preferencesRepository, @NonNull String name, @NonNull String email) {
        User user = createTestUser(userRepository, name, email);
        preferencesRepository.insertDefault(user.getId());
        return user;
    }
}
