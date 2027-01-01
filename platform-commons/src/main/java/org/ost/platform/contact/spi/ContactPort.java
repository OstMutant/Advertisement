package org.ost.platform.contact.spi;

import lombok.NonNull;
import org.ost.platform.contact.dto.ContactInfoDto;
import org.ost.platform.contact.dto.ContactViewCountDto;
import org.ost.platform.contact.model.ContactChannel;
import org.ost.platform.core.model.EntityType;

import java.util.List;
import java.util.Optional;

/**
 * Owns contact_info (phone/telegram/viber attached to an owning entity; only PROVIDER_PROFILE owns contacts) and
 * contact_view (reveal/click events, never updated, deleted only by the retention cleanup), generic over the owning
 * entity. No knowledge of provider-profile or advertisement internals. Implementation lives in
 * contact-spring-boot-starter.
 */
public interface ContactPort {

    Optional<ContactInfoDto> find(@NonNull EntityType entityType, @NonNull Long entityId);

    /** Upserts the {@code contact_info} row for {@code (entityType, entityId)}. {@code dto.version()}
     *  must be the value the caller last read (null when creating); a stale value throws
     *  {@link org.ost.platform.core.StaleWriteException}. */
    ContactInfoDto save(@NonNull ContactInfoDto dto);

    /** Records one reveal/click event; a null viewerId marks an anonymous reveal and revealedValue keeps the value shown at that time. */
    void recordView(@NonNull EntityType entityType, @NonNull Long entityId, @NonNull ContactChannel channel, Long viewerId, String revealedValue);

    /** Reveal counts per channel for the current calendar month, counting only reveals that showed the current value
     *  in the same entity's {@code contact_info}; a channel with none is omitted. */
    List<ContactViewCountDto> countViewsThisMonth(@NonNull EntityType entityType, @NonNull Long entityId);

    /** Deletes the {@code contact_info} row for this entity, if any; the {@code contact_view} history is not touched. */
    void delete(@NonNull EntityType entityType, @NonNull Long entityId);
}
