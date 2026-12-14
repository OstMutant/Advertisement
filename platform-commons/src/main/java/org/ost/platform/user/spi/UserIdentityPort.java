package org.ost.platform.user.spi;

import lombok.NonNull;

import java.util.Optional;

/**
 * Maps the identity a token issuer names (issuer and subject) to a local account, one subject per account and issuer.
 * Implementation lives in user-spring-boot-starter.
 */
public interface UserIdentityPort {

    /** The account behind the pair, empty when the pair is unknown or the account is deleted. */
    Optional<Long> findActorId(@NonNull String issuer, @NonNull String subject);

    /** The subject of the account for this issuer, created once as a random UUID when none is stored. */
    String subjectFor(@NonNull String issuer, @NonNull Long actorId);

    /** Records the pair for the account; fails when the pair, or a subject of the account for this issuer, already exists. */
    void link(@NonNull String issuer, @NonNull String subject, @NonNull Long actorId);
}
