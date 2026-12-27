package org.ost.integrationtests.level1.user;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.ost.integrationtests.AbstractPostgresIntegrationTest;
import org.ost.integrationtests.support.RepositoryTestSupport;
import org.ost.integrationtests.support.TestDataCleaner;
import org.ost.platform.user.model.Role;
import org.ost.user.config.UserAutoConfiguration;
import org.ost.user.entity.User;
import org.ost.user.repository.UserRepository;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.crypto.password.PasswordEncoder;

import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

/** Verifies a password sign-in through the user starter's authentication manager: looked up by e-mail, it names the user id and keeps nothing else of the account. */
@SpringBootTest(classes = {
        UserAutoConfiguration.class,
        RepositoryTestSupport.class
})
class PasswordSignInTest extends AbstractPostgresIntegrationTest {

    private static final String PASSWORD = "secret-password";

    @Autowired private AuthenticationManager authenticationManager;
    @Autowired private PasswordEncoder passwordEncoder;
    @Autowired private UserRepository userRepository;
    @Autowired private JdbcClient jdbcClient;

    @BeforeEach
    void cleanDatabase() {
        TestDataCleaner.cleanAll(jdbcClient);
    }

    @Test
    void signInByEmail_returnsTheUserIdAsNameAndPrincipal() {
        String email = "sign-in-" + UUID.randomUUID() + "@example.com";
        User user = userRepository.save(User.builder()
                .name("Sign In User")
                .email(email)
                .passwordHash(passwordEncoder.encode(PASSWORD))
                .role(Role.USER)
                .build());

        Authentication authentication = authenticationManager.authenticate(new UsernamePasswordAuthenticationToken(email, PASSWORD));

        String id = String.valueOf(user.getId());
        assertThat(authentication.getName()).isEqualTo(id);
        assertThat(authentication.getPrincipal()).isEqualTo(id);
        assertThat(authentication.getCredentials()).isNull();
        assertThat(authentication.getAuthorities()).extracting(GrantedAuthority::getAuthority).contains("ROLE_USER");
    }

    @Test
    void passwordsAreHashedWithTheCheapTestStrength() {
        assertThat(passwordEncoder.encode(PASSWORD)).startsWith("{bcrypt}$2a$04$");
    }
}
