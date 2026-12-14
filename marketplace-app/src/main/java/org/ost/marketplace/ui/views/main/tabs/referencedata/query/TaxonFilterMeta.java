package org.ost.marketplace.ui.views.main.tabs.referencedata.query;

import org.ost.marketplace.ui.query.filter.ValidationPredicates;
import org.ost.marketplace.ui.query.filter.ValidationService;
import lombok.AccessLevel;
import lombok.NoArgsConstructor;
import org.ost.marketplace.ui.query.filter.FilterFieldMeta;
import org.ost.platform.taxon.dto.TaxonFilterDto;
import org.ost.platform.taxon.model.TaxonStateFilter;

import java.time.Instant;
import java.time.LocalDateTime;
import java.util.function.BiPredicate;
import java.util.Objects;

import static org.ost.marketplace.ui.views.utils.SupportUtil.nullIfBlank;
import static org.ost.marketplace.ui.query.utils.TimeZoneUtil.toInstant;
import static org.ost.platform.taxon.dto.TaxonFilterDto.Fields.*;

/** Taxon filter fields; an empty state field means the default, active entries only, and the date fields are validated as range pairs. */
@NoArgsConstructor(access = AccessLevel.PRIVATE)
public class TaxonFilterMeta {

    private static final BiPredicate<ValidationService<TaxonFilterDto>, TaxonFilterDto> createdValid =
            ValidationPredicates.range(createdAtStart, createdAtEnd);

    private static final BiPredicate<ValidationService<TaxonFilterDto>, TaxonFilterDto> updatedValid =
            ValidationPredicates.range(updatedAtStart, updatedAtEnd);

    public static final FilterFieldMeta<String, TaxonFilterDto, String> NAME =
            FilterFieldMeta.of(name, TaxonFilterDto::getName, (dto, v) -> dto.setName(nullIfBlank(v)));

    public static final FilterFieldMeta<TaxonStateFilter, TaxonFilterDto, TaxonStateFilter> STATE =
            FilterFieldMeta.of(state,
                    dto -> dto.getState() == TaxonStateFilter.ACTIVE ? null : dto.getState(),
                    (dto, v) -> dto.setState(Objects.requireNonNullElse(v, TaxonStateFilter.ACTIVE)));

    public static final FilterFieldMeta<LocalDateTime, TaxonFilterDto, Instant> CREATED_AT_START =
            FilterFieldMeta.of(createdAtStart, TaxonFilterDto::getCreatedAtStart,
                    (dto, v) -> dto.setCreatedAtStart(toInstant(v)), createdValid);

    public static final FilterFieldMeta<LocalDateTime, TaxonFilterDto, Instant> CREATED_AT_END =
            FilterFieldMeta.of(createdAtEnd, TaxonFilterDto::getCreatedAtEnd,
                    (dto, v) -> dto.setCreatedAtEnd(toInstant(v)), createdValid);

    public static final FilterFieldMeta<LocalDateTime, TaxonFilterDto, Instant> UPDATED_AT_START =
            FilterFieldMeta.of(updatedAtStart, TaxonFilterDto::getUpdatedAtStart,
                    (dto, v) -> dto.setUpdatedAtStart(toInstant(v)), updatedValid);

    public static final FilterFieldMeta<LocalDateTime, TaxonFilterDto, Instant> UPDATED_AT_END =
            FilterFieldMeta.of(updatedAtEnd, TaxonFilterDto::getUpdatedAtEnd,
                    (dto, v) -> dto.setUpdatedAtEnd(toInstant(v)), updatedValid);
}
