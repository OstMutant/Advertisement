package org.ost.platform.user.spi;

import lombok.NonNull;
import org.ost.platform.user.dto.UserDto;
import org.ost.platform.user.dto.UserFilterDto;
import org.ost.platform.user.model.EmailAddress;
import org.springframework.data.domain.Sort;

import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

/**
 * Query side: find/filter users, resolve profile data by id/email, batched name/existence lookups.
 * Implementation lives in user-spring-boot-starter.
 */
public interface UserPort {

    List<UserDto> getFiltered(@NonNull UserFilterDto filter, int page, int size, @NonNull Sort sort);

    /** Offset-based variant of {@link #getFiltered} for a raw row offset that need not be a multiple of limit. */
    List<UserDto> getFilteredByOffset(@NonNull UserFilterDto filter, long offset, int limit, @NonNull Sort sort);

    int count(@NonNull UserFilterDto filter);

    Optional<UserDto> findById(@NonNull Long id);

    /** Like {@link #findById} but empty for a soft-deleted user. */
    Optional<UserDto> findActiveById(@NonNull Long id);

    Optional<UserDto> findByEmail(@NonNull EmailAddress email);

    Set<Long> findExistingIds(@NonNull Set<Long> ids);

    /** Ids of the accounts, soft-deleted ones included, whose name contains {@code name} ignoring case. */
    Set<Long> findIdsByName(@NonNull String name);

    Set<Long> findDeletedIds(@NonNull Set<Long> ids);

    Map<Long, String> findActorNames(@NonNull Collection<Long> ids);

    Map<Long, UserDto> findByIds(@NonNull Set<Long> ids);

    /** Ids of soft-deleted accounts past the given retention window, candidates for a retention purge. */
    Set<Long> findIdsDeletedOlderThan(int retentionDays);
}
