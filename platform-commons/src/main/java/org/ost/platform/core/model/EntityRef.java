package org.ost.platform.core.model;

/** Owner reference of one entity: its EntityType plus its id. */
public record EntityRef(EntityType entityType, Long entityId) {
}
