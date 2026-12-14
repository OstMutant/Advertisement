package org.ost.platform.advertisement.dto;

import jakarta.validation.constraints.Size;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;
import lombok.experimental.FieldNameConstants;
import org.ost.platform.advertisement.model.AdKind;
import org.ost.platform.core.validation.ValidRange;

import java.time.Instant;
import java.util.Set;

/** Advertisement list filter; each created/updated window is validated so its start is never after its end. */
@FieldNameConstants
@Data
@AllArgsConstructor
@NoArgsConstructor
@Builder(toBuilder = true)
@ValidRange(start = "createdAtStart", end = "createdAtEnd", message = "createdAtStart must not be after createdAtEnd")
@ValidRange(start = "updatedAtStart", end = "updatedAtEnd", message = "updatedAtStart must not be after updatedAtEnd")
public class AdvertisementFilterDto {

    @Size(max = 255, message = "Name must not exceed 255 characters")
    private String title;

    private Instant createdAtStart;
    private Instant createdAtEnd;
    private Instant updatedAtStart;
    private Instant updatedAtEnd;

    private Set<Long> categoryIds;
    private Long cityTaxonId;
    private Set<AdKind> adKinds;

    public static AdvertisementFilterDto empty() {
        return new AdvertisementFilterDto();
    }
}
