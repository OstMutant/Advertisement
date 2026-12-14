package org.ost.marketplace.ui.dto;

/** Form DTO whose id can be assigned after the entity is first persisted. */
public interface EditDto extends Identifiable {

    void setId(Long id);
}
