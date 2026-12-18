package org.ost.platform.taxon.dto;

import lombok.Builder;
import lombok.NonNull;
import lombok.Value;

/** Name and description of one taxon entry in one locale. */
@Value
@Builder
public class TaxonTranslationDto {
    public static final int NAME_MAX_LENGTH        = 255;
    public static final int DESCRIPTION_MAX_LENGTH = 2000;

    @NonNull String locale;
    @NonNull String name;
    @NonNull String description;
}
