package org.ost.contact.entity;

import lombok.Builder;
import lombok.Value;
import lombok.experimental.FieldNameConstants;
import org.ost.platform.core.model.EntityType;
import org.springframework.data.annotation.CreatedDate;
import org.springframework.data.annotation.Id;
import org.springframework.data.annotation.LastModifiedDate;
import org.springframework.data.annotation.Version;
import org.springframework.data.relational.core.mapping.Table;

import java.time.Instant;

/** The phone, Telegram and Viber of an owning entity: at most one row per entity (a PROVIDER_PROFILE), no FK, resolved only via ContactPort. */
@Value
@Builder
@FieldNameConstants
@Table("contact_info")
public class ContactInfo {

    @Id
    Long id;

    EntityType entityType;
    Long entityId;
    String phone;
    String telegram;
    String viber;

    @CreatedDate
    Instant createdAt;

    // Set by Spring Data JDBC on save and read back by ContactRepository's ROW_MAPPER.
    @LastModifiedDate
    Instant updatedAt;

    @Version
    Long version;
}
