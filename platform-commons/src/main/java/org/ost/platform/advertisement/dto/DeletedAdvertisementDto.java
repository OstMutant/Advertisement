package org.ost.platform.advertisement.dto;

import java.time.Instant;

/** The owner and the deletion moment of an advertisement that is being restored. */
public record DeletedAdvertisementDto(Long ownerId, Instant deletedAt) {
}
