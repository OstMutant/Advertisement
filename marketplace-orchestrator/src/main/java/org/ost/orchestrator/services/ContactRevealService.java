package org.ost.orchestrator.services;

import lombok.NonNull;
import org.ost.platform.contact.model.ContactChannel;
import org.ost.platform.core.RateLimitDefinition;
import org.ost.platform.core.RateLimiter;
import org.ost.platform.core.model.EntityType;
import org.springframework.stereotype.Service;

import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.NoSuchElementException;
import java.util.Optional;
import java.util.Set;

/** The contact-reveal use case shared by the Vaadin UI and the REST API: rate limit, channel lookup, view recording and the deep link, in one place. */
@Service
public class ContactRevealService {

    private static final RateLimitDefinition REVEALS = new RateLimitDefinition("contact-reveals", 30, Duration.ofMinutes(15));

    private final RateLimiter limiter;
    private final ContactAccessService contactAccessService;
    private final EntityExistenceService entityExistenceService;

    public ContactRevealService(@NonNull RateLimiterFactory rateLimiters, @NonNull ContactAccessService contactAccessService,
            @NonNull EntityExistenceService entityExistenceService) {
        this.limiter = rateLimiters.create(REVEALS);
        this.contactAccessService = contactAccessService;
        this.entityExistenceService = entityExistenceService;
    }

    /** The value of one revealed channel and, for messengers, the link that opens the chat; {@code deepLink} is null for a phone. */
    public record RevealedContact(ContactChannel channel, String value, String deepLink) {
    }

    /** The channels that are set for the entity (an advertisement shows its owner's provider-profile contact), without their values; {@code NoSuchElementException} when the entity does not exist. */
    public List<ContactChannel> availableChannels(@NonNull EntityType entityType, @NonNull Long entityId) {
        if (entityExistenceService.findExisting(entityType, Set.of(entityId)).isEmpty()) {
            throw new NoSuchElementException(entityType + " " + entityId + " not found");
        }
        return contactAccessService.resolveContact(entityType, entityId)
                .map(contact -> contact.presentChannels().stream().map(Map.Entry::getKey).toList())
                .orElse(List.of());
    }

    /** Counts the attempt against the client-address and viewer limit (throws TooManyAttemptsException when reached), then returns the channel's value and deep link, recording the view only when the channel is set. */
    public Optional<RevealedContact> reveal(@NonNull EntityType entityType, @NonNull Long entityId,
            @NonNull ContactChannel channel, Long viewerId, @NonNull String clientAddress) {
        String key = viewerId != null ? clientAddress + "|" + viewerId : clientAddress;
        limiter.checkAllowed(key, "Too many contact reveals, try again later");
        limiter.recordAttempt(key);

        Optional<RevealedContact> revealed = contactAccessService.resolveContact(entityType, entityId)
                .flatMap(contact -> contact.presentChannels().stream().filter(entry -> entry.getKey() == channel).findFirst())
                .map(entry -> new RevealedContact(channel, entry.getValue(), deepLink(channel, entry.getValue())));
        revealed.ifPresent(contact -> contactAccessService.recordView(entityType, entityId, channel, viewerId, contact.value()));
        return revealed;
    }

    private static String deepLink(ContactChannel channel, String value) {
        return switch (channel) {
            case PHONE -> null;
            case TELEGRAM -> "https://t.me/" + value;
            case VIBER -> "viber://chat?number=" + URLEncoder.encode(value, StandardCharsets.UTF_8);
        };
    }
}
