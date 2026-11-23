package org.ost.marketplace.ui.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

/** Mutable category form model with English and Ukrainian name and description. */
@NoArgsConstructor
@AllArgsConstructor
@Builder
@Getter
@Setter
public class CategoryEditDto implements EditDto {

    private Long   id;
    private String nameEn;
    private String descriptionEn;
    private String nameUk;
    private String descriptionUk;
}
