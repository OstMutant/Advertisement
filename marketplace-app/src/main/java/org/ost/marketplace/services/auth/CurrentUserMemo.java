package org.ost.marketplace.services.auth;

import lombok.NonNull;
import org.ost.orchestrator.spi.CurrentUserChangeHook;
import org.ost.platform.user.dto.UserDto;
import org.springframework.stereotype.Component;
import org.springframework.web.context.request.RequestAttributes;
import org.springframework.web.context.request.RequestContextHolder;

import java.util.HashMap;
import java.util.Map;
import java.util.Optional;
import java.util.function.Function;

/** Remembers, per actor id and for one HTTP request, the account and saved language read for the current user; without a request every call reads. Depends on no other bean, so a write path can report to it without a cycle. */
@Component
public class CurrentUserMemo implements CurrentUserChangeHook {

    private static final String ATTRIBUTE = CurrentUserMemo.class.getName();

    public Optional<UserDto> user(@NonNull Long actorId, @NonNull Function<Long, Optional<UserDto>> read) {
        return remembered(RequestMemo::users, actorId, read);
    }

    public Optional<String> locale(@NonNull Long actorId, @NonNull Function<Long, Optional<String>> read) {
        return remembered(RequestMemo::locales, actorId, read);
    }

    @Override
    public void onUserChanged(@NonNull Long userId) {
        currentRequestMemo().ifPresent(memo -> {
            memo.users().remove(userId);
            memo.locales().remove(userId);
        });
    }

    private static <T> T remembered(Function<RequestMemo, Map<Long, T>> values, Long actorId, Function<Long, T> read) {
        return currentRequestMemo()
                .map(memo -> values.apply(memo).computeIfAbsent(actorId, read))
                .orElseGet(() -> read.apply(actorId));
    }

    private static Optional<RequestMemo> currentRequestMemo() {
        return Optional.ofNullable(RequestContextHolder.getRequestAttributes()).map(CurrentUserMemo::memoOf);
    }

    private static RequestMemo memoOf(RequestAttributes request) {
        return Optional.ofNullable(request.getAttribute(ATTRIBUTE, RequestAttributes.SCOPE_REQUEST))
                .map(RequestMemo.class::cast)
                .orElseGet(() -> {
                    RequestMemo memo = new RequestMemo(new HashMap<>(), new HashMap<>());
                    request.setAttribute(ATTRIBUTE, memo, RequestAttributes.SCOPE_REQUEST);
                    return memo;
                });
    }

    /** What one request has already read, keyed by actor id. */
    private record RequestMemo(Map<Long, Optional<UserDto>> users, Map<Long, Optional<String>> locales) {
    }
}
