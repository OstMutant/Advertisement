package org.ost.user.services;

import lombok.NonNull;
import lombok.RequiredArgsConstructor;
import org.ost.user.repository.UserExternalIdentityRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Optional;
import java.util.UUID;

/** Resolves and records the issuer and subject pairs of local accounts, generating a random subject the first time one is asked for. */
@Service
@RequiredArgsConstructor
public class UserIdentityService {

    private final UserExternalIdentityRepository repository;

    public Optional<Long> findActorId(@NonNull String issuer, @NonNull String subject) {
        return repository.findActorId(issuer, subject);
    }

    @Transactional
    public String subjectFor(@NonNull String issuer, @NonNull Long actorId) {
        repository.insertIfAbsent(issuer, UUID.randomUUID().toString(), actorId);
        return repository.findSubject(issuer, actorId).orElseThrow();
    }

    @Transactional
    public void link(@NonNull String issuer, @NonNull String subject, @NonNull Long actorId) {
        repository.insert(issuer, subject, actorId);
    }
}
