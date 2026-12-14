package org.ost.platform.taxon.dto;

import jakarta.validation.constraints.Size;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;
import lombok.NonNull;
import lombok.experimental.FieldNameConstants;
import org.ost.platform.core.validation.ValidRange;
import org.ost.platform.taxon.model.TaxonStateFilter;

import java.time.Instant;

/** Taxon list filter: a part of the name in any language, the soft-delete state (active entries by default), and validated created and updated periods. */
@FieldNameConstants
@Data
@AllArgsConstructor
@NoArgsConstructor
@Builder(toBuilder = true)
@ValidRange(start = "createdAtStart", end = "createdAtEnd", message = "createdAtStart must not be after createdAtEnd")
@ValidRange(start = "updatedAtStart", end = "updatedAtEnd", message = "updatedAtStart must not be after updatedAtEnd")
public class TaxonFilterDto {

    public static final int NAME_MAX_LENGTH = 255;

    @Size(max = NAME_MAX_LENGTH, message = "Name must not exceed 255 characters")
    private String name;

    @NonNull
    @Builder.Default
    private TaxonStateFilter state = TaxonStateFilter.ACTIVE;

    private Instant createdAtStart;
    private Instant createdAtEnd;
    private Instant updatedAtStart;
    private Instant updatedAtEnd;

    public static TaxonFilterDto empty() {
        return new TaxonFilterDto();
    }

    public static TaxonFilterDto of(@NonNull TaxonStateFilter state) {
        return builder().state(state).build();
    }
}
