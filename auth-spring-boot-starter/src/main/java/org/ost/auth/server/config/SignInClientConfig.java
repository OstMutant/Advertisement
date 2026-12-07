package org.ost.auth.server.config;

import org.ost.auth.server.services.SignInClientService;
import org.ost.auth.server.spi.SignInClientPortImpl;
import org.ost.platform.auth.spi.SignInClientPort;
import org.ost.platform.core.ComponentFactory;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.oauth2.server.authorization.OAuth2AuthorizationService;
import org.springframework.security.oauth2.server.authorization.client.RegisteredClientRepository;

/** The consent page's view of a client: the service, the {@link SignInClientPort} over it and the optional-port factory, present only with the sign-in server. */
@Configuration(proxyBeanMethods = false)
@ConditionalOnAuthorizationServer
public class SignInClientConfig {

    @Bean
    public SignInClientService signInClientService(RegisteredClientRepository clients, OAuth2AuthorizationService authorizations) {
        return new SignInClientService(clients, authorizations);
    }

    @Bean
    public SignInClientPort signInClientPort(SignInClientService service) {
        return new SignInClientPortImpl(service);
    }

    @Bean
    public ComponentFactory<SignInClientPort> signInClientPortFactory(ObjectProvider<SignInClientPort> provider) {
        return new ComponentFactory<>(provider);
    }
}
