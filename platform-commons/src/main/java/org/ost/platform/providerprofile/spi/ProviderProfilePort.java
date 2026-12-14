package org.ost.platform.providerprofile.spi;

import lombok.NonNull;
import org.ost.platform.core.model.CreationChannel;
import org.ost.platform.core.model.SqlColumn;
import org.ost.platform.core.model.SqlPredicate;
import org.ost.platform.providerprofile.dto.ProviderProfileDto;
import org.ost.platform.providerprofile.dto.ProviderProfileFilterDto;
import org.ost.platform.providerprofile.dto.ProviderProfileSaveDto;
import org.ost.platform.providerprofile.dto.ProviderProfileScope;
import org.springframework.data.domain.Sort;

import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

/**
 * CRUD provider profiles (MASTER/SHOP/SUPPORT kinds), filtered/paginated queries, and the
 * purge-safety helper (findOwnerIds) used when a user account is deleted, and the locking existence predicate.
 * Implementation lives in provider-profile-spring-boot-starter.
 */
public interface ProviderProfilePort {

    default List<ProviderProfileDto> getFiltered(@NonNull ProviderProfileFilterDto filter, int page, int size, @NonNull Sort sort) {
        return getFiltered(filter, page, size, sort, ProviderProfileScope.ALL);
    }

    /** Like the plain variant, limited and ordered by the scope: only the ids it names (null names none and restricts nothing, an empty set matches nothing), its pinned groups before (or after) every other profile. */
    List<ProviderProfileDto> getFiltered(@NonNull ProviderProfileFilterDto filter, int page, int size, @NonNull Sort sort, @NonNull ProviderProfileScope scope);

    default int count(@NonNull ProviderProfileFilterDto filter) {
        return count(filter, ProviderProfileScope.ALL);
    }

    int count(@NonNull ProviderProfileFilterDto filter, @NonNull ProviderProfileScope scope);

    Optional<ProviderProfileDto> findById(@NonNull Long id);

    Optional<ProviderProfileDto> findByActorId(@NonNull Long actorId);

    /** The profiles with these ids keyed by id; an id without a profile is absent from the map. */
    Map<Long, ProviderProfileDto> findByIds(@NonNull Set<Long> ids);

    /** The profiles owned by these actors keyed by actor id; an actor without a profile is absent from the map. */
    Map<Long, ProviderProfileDto> findByActorIds(@NonNull Set<Long> actorIds);

    /** {@code targetUserId} owns the profile, {@code actingUserId} is the auditing actor; {@code kind == SUPPORT} needs {@code actingUserIsPrivileged}, else {@link IllegalStateException}; a profile already SUPPORT may be saved without it. */
    Long save(@NonNull ProviderProfileSaveDto dto, @NonNull Long targetUserId, @NonNull Long actingUserId, boolean actingUserIsPrivileged);

    /** {@code version} must be the value last read; a stale value throws {@link org.ost.platform.core.StaleWriteException}. */
    void delete(@NonNull Long id, Long version);

    Set<Long> findExistingIds(@NonNull Set<Long> ids);

    /** Subset of {@code userIds} that own a provider profile. */
    Set<Long> findOwnerIds(@NonNull Set<Long> userIds);

    /** A predicate over the caller's own profile-id column: true when that profile exists, locking its row until the caller's transaction ends. */
    SqlPredicate existsPredicate(@NonNull SqlColumn profileId);

    /** Stores how the entry was created; {@link IllegalStateException} when no entry has this id. */
    void recordCreationChannel(@NonNull Long id, @NonNull CreationChannel channel);

    /** How the entry was created; empty when unknown or when there is no such entry. */
    Optional<CreationChannel> findCreationChannel(@NonNull Long id);
}
