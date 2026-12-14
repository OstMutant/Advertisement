package org.ost.integrationtests.support;

import org.ost.advertisement.config.AdvertisementAutoConfiguration;
import org.ost.attachment.config.AttachmentAutoConfiguration;
import org.ost.audit.config.AuditAutoConfiguration;
import org.ost.auth.config.AuthAutoConfiguration;
import org.ost.contact.config.ContactAutoConfiguration;
import org.ost.counter.config.CounterAutoConfiguration;
import org.ost.feedback.config.FeedbackAutoConfiguration;
import org.ost.orchestrator.config.OrchestratorAutoConfiguration;
import org.ost.promotion.config.PromotionAutoConfiguration;
import org.ost.provider.config.ProviderProfileAutoConfiguration;
import org.ost.restapi.config.RestApiAutoConfiguration;
import org.ost.taxon.config.TaxonAutoConfiguration;
import org.ost.user.config.UserAutoConfiguration;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Import;

/** The classes a test of the whole REST stack boots: every starter, the orchestrator, the REST adapter and the shared test wiring. */
@Configuration(proxyBeanMethods = false)
@Import({
        UserAutoConfiguration.class,
        AuthAutoConfiguration.class,
        TaxonAutoConfiguration.class,
        AttachmentAutoConfiguration.class,
        AuditAutoConfiguration.class,
        AdvertisementAutoConfiguration.class,
        ProviderProfileAutoConfiguration.class,
        ContactAutoConfiguration.class,
        CounterAutoConfiguration.class,
        FeedbackAutoConfiguration.class,
        PromotionAutoConfiguration.class,
        OrchestratorAutoConfiguration.class,
        RestApiAutoConfiguration.class,
        RestApiTestSupport.class,
        RepositoryTestSupport.class
})
public class RestApiTestStack {
}
