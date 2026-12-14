package org.ost.user.spi;

import lombok.NonNull;
import lombok.RequiredArgsConstructor;
import org.ost.platform.user.dto.SignUpDto;
import org.ost.platform.user.dto.UserProfileDto;
import org.ost.platform.user.spi.UserAccountPort;
import org.ost.user.services.UserService;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.util.Set;

/** Delegates every {@link UserAccountPort} method to {@code UserService} -- no business logic of its own. */
@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class UserAccountPortImpl implements UserAccountPort {

    private final UserService userService;

    @Override
    @Transactional
    public void save(@NonNull UserProfileDto dto, @NonNull Long actingUserId) {
        userService.save(dto, actingUserId);
    }

    @Override
    @Transactional
    public void delete(@NonNull Long userId, @NonNull Long actingUserId) {
        userService.delete(userId, actingUserId);
    }

    /** Never inside a transaction: the service owns its own, so a counted failure is committed before the refusal is thrown. */
    @Override
    @Transactional(propagation = Propagation.NEVER)
    public void register(@NonNull SignUpDto dto, @NonNull String clientIp) {
        userService.register(dto, clientIp);
    }

    @Override
    @Transactional
    public void purge(@NonNull Set<Long> ids) {
        userService.purge(ids);
    }
}
