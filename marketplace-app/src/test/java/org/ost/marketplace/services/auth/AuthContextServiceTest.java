package org.ost.marketplace.services.auth;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.ost.orchestrator.services.ActorLookupService;
import org.ost.orchestrator.services.UserProfileService;
import org.ost.platform.user.dto.UserDto;
import org.ost.platform.user.model.Role;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.security.authentication.AnonymousAuthenticationToken;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.AuthorityUtils;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.web.authentication.preauth.PreAuthenticatedAuthenticationToken;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;

import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

/** The current user read from the actor id an authentication names: both token shapes, visitors, deleted accounts, and the per-request memo. */
@ExtendWith(MockitoExtension.class)
class AuthContextServiceTest {

    private static final Long ACTOR_ID = 42L;
    private static final Long OTHER_ID = 43L;

    @Mock private ActorLookupService actorLookupService;
    @Mock private UserProfileService userProfileService;

    private final CurrentUserMemo memo = new CurrentUserMemo();

    private AuthContextService service;

    @BeforeEach
    void setUp() {
        service = new AuthContextService(actorLookupService, userProfileService, memo);
    }

    @AfterEach
    void tearDown() {
        SecurityContextHolder.clearContext();
        RequestContextHolder.resetRequestAttributes();
    }

    @Test
    void passwordSignIn_namesTheActorByAStringPrincipal() {
        signInByPassword(ACTOR_ID);
        when(actorLookupService.findActiveById(ACTOR_ID)).thenReturn(Optional.of(user(ACTOR_ID, "Name")));

        assertThat(service.getCurrentActorId()).contains(ACTOR_ID);
        assertThat(service.getCurrentUser()).contains(user(ACTOR_ID, "Name"));
    }

    @Test
    void apiKey_namesTheActorByALongPrincipal() {
        SecurityContextHolder.getContext().setAuthentication(new PreAuthenticatedAuthenticationToken(ACTOR_ID, null, List.of()));
        when(userProfileService.findLocale(ACTOR_ID)).thenReturn(Optional.of("uk"));

        assertThat(service.getCurrentActorId()).contains(ACTOR_ID);
        assertThat(service.getCurrentUserLocale()).contains("uk");
    }

    @Test
    void anonymousAuthentication_isNoActor() {
        SecurityContextHolder.getContext().setAuthentication(
                new AnonymousAuthenticationToken("key", "anonymousUser", AuthorityUtils.createAuthorityList("ROLE_ANONYMOUS")));

        assertThat(service.getCurrentActorId()).isEmpty();
        assertThat(service.getCurrentUser()).isEmpty();
        assertThat(service.getCurrentUserLocale()).isEmpty();
        verifyNoInteractions(actorLookupService, userProfileService);
    }

    @Test
    void noAuthentication_isNoActor() {
        assertThat(service.getCurrentActorId()).isEmpty();
        assertThat(service.getCurrentUser()).isEmpty();
        assertThat(service.getCurrentUserLocale()).isEmpty();
        verifyNoInteractions(actorLookupService, userProfileService);
    }

    @Test
    void deletedAccount_hasNoCurrentUser() {
        signInByPassword(ACTOR_ID);
        when(actorLookupService.findActiveById(ACTOR_ID)).thenReturn(Optional.empty());

        assertThat(service.getCurrentUser()).isEmpty();
    }

    @Test
    void withinOneRequest_theUserAndTheLanguageAreReadOnce() {
        startRequest();
        signInByPassword(ACTOR_ID);
        when(actorLookupService.findActiveById(ACTOR_ID)).thenReturn(Optional.of(user(ACTOR_ID, "Name")));
        when(userProfileService.findLocale(ACTOR_ID)).thenReturn(Optional.empty());

        service.getCurrentUser();
        service.getCurrentUser();
        service.getCurrentUserLocale();
        service.getCurrentUserLocale();

        verify(actorLookupService).findActiveById(ACTOR_ID);
        verify(userProfileService).findLocale(ACTOR_ID);
    }

    @Test
    void theNextRequest_readsAgain() {
        signInByPassword(ACTOR_ID);
        when(actorLookupService.findActiveById(ACTOR_ID)).thenReturn(Optional.of(user(ACTOR_ID, "Name")));

        startRequest();
        service.getCurrentUser();
        startRequest();
        service.getCurrentUser();

        verify(actorLookupService, times(2)).findActiveById(ACTOR_ID);
    }

    @Test
    void withoutARequest_everyCallReads() {
        signInByPassword(ACTOR_ID);
        when(userProfileService.findLocale(ACTOR_ID)).thenReturn(Optional.of("uk"), Optional.of("en"));

        assertThat(service.getCurrentUserLocale()).contains("uk");
        assertThat(service.getCurrentUserLocale()).contains("en");
    }

    @Test
    void anotherActorInTheSameRequest_neverGetsTheRememberedData() {
        startRequest();
        when(actorLookupService.findActiveById(ACTOR_ID)).thenReturn(Optional.of(user(ACTOR_ID, "First")));
        when(actorLookupService.findActiveById(OTHER_ID)).thenReturn(Optional.of(user(OTHER_ID, "Second")));

        signInByPassword(ACTOR_ID);
        assertThat(service.getCurrentUser()).contains(user(ACTOR_ID, "First"));
        signInByPassword(OTHER_ID);
        assertThat(service.getCurrentUser()).contains(user(OTHER_ID, "Second"));
    }

    @Test
    void afterTheChangeHook_theNewDataIsRead() {
        startRequest();
        signInByPassword(ACTOR_ID);
        when(actorLookupService.findActiveById(ACTOR_ID))
                .thenReturn(Optional.of(user(ACTOR_ID, "Old")), Optional.of(user(ACTOR_ID, "New")));
        when(userProfileService.findLocale(ACTOR_ID)).thenReturn(Optional.of("en"), Optional.of("uk"));
        service.getCurrentUser();
        service.getCurrentUserLocale();

        memo.onUserChanged(ACTOR_ID);

        assertThat(service.getCurrentUser()).contains(user(ACTOR_ID, "New"));
        assertThat(service.getCurrentUserLocale()).contains("uk");
    }

    private static void startRequest() {
        RequestContextHolder.setRequestAttributes(new ServletRequestAttributes(new MockHttpServletRequest()));
    }

    private static void signInByPassword(Long actorId) {
        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken(String.valueOf(actorId), null, List.of()));
    }

    private static UserDto user(Long id, String name) {
        return new UserDto(id, name, "user@example.com", Role.USER, null, null, 0L);
    }
}
