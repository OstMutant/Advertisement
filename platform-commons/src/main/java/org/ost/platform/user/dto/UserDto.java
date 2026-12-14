package org.ost.platform.user.dto;

import lombok.experimental.FieldNameConstants;
import org.ost.platform.user.model.Role;

import java.time.Instant;

/** Public user view with name, email, role and version; carries no password. */
@FieldNameConstants
public record UserDto(
        Long id,
        String name,
        String email,
        Role role,
        Instant createdAt,
        Instant updatedAt,
        Long version
) {}
