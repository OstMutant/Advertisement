package org.ost.platform.advertisement.dto;

import lombok.Builder;
import lombok.Value;
import lombok.experimental.FieldNameConstants;
import org.ost.platform.advertisement.model.AdKind;

import java.time.Instant;
import java.util.List;
import java.util.Set;

/** Read model of an advertisement with author and taxon names resolved for display; ownership is createdBy. */
@Value
@Builder(toBuilder = true)
@FieldNameConstants
public class AdvertisementInfoDto {

    Long id;
    String title;
    String description;
    AdKind adKind;
    Instant createdAt;
    Instant updatedAt;
    Long createdBy;
    String createdByUserName;
    String createdByUserEmail;
    String mediaUrl;
    String mediaContentType;
    Integer mediaCount;
    Set<Long> categoryIds;
    List<String> categoryNames;
    Long cityTaxonId;
    String cityName;
    Long version;

    public Long getOwnerUserId() {
        return createdBy;
    }
}
