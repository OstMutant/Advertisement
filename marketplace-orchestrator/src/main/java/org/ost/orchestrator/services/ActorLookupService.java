package org.ost.orchestrator.services;

import lombok.NonNull;
import lombok.RequiredArgsConstructor;
import org.ost.orchestrator.exception.AccessDeniedException;
import org.ost.platform.core.ComponentFactory;
import org.ost.platform.user.dto.UserDto;
import org.ost.platform.user.spi.UserPort;
import org.springframework.stereotype.Service;

import java.util.Collection;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

/** Shared read-only {@link UserPort} lookups reused by every domain's display-enrichment step. */
@Service
@RequiredArgsConstructor
public class ActorLookupService {

    private final ComponentFactory<UserPort> userPortFactory;

    public Map<Long, UserDto> findByIds(@NonNull Set<Long> ids) {
        return userPortFactory.findIfAvailable()
                .map(p -> p.findByIds(ids))
                .orElse(Map.of());
    }

    public Optional<UserDto> findById(@NonNull Long id) {
        return userPortFactory.findIfAvailable().flatMap(p -> p.findById(id));
    }

    /** Like {@link #findById} but empty for a soft-deleted account, so a deleted actor holds no rights. */
    public Optional<UserDto> findActiveById(@NonNull Long id) {
        return userPortFactory.findIfAvailable().flatMap(p -> p.findActiveById(id));
    }

    /** Throws unless the account is active, so a soft-deleted actor cannot write. */
    public void requireActive(@NonNull Long id) {
        findActiveById(id).orElseThrow(() -> new AccessDeniedException("User " + id + " is not active"));
    }

    public Map<Long, String> findActorNames(@NonNull Collection<Long> ids) {
        return userPortFactory.findIfAvailable()
                .map(p -> p.findActorNames(ids))
                .orElse(Map.of());
    }

    public Set<Long> findDeletedIds(@NonNull Set<Long> ids) {
        return userPortFactory.findIfAvailable()
                .map(p -> p.findDeletedIds(ids))
                .orElse(Set.of());
    }
}
