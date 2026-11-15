package org.ost.platform.user.dto;

import lombok.experimental.FieldNameConstants;
import org.ost.platform.user.model.Role;

/** Minimal user view of id, name, role and version, without email. */
@FieldNameConstants
public record UserProfileDto(
        Long id,
        String name,
        Role role,
        Long version
) {}
