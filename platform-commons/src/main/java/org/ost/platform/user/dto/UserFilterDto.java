package org.ost.platform.user.dto;

import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.Size;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;
import lombok.experimental.FieldNameConstants;
import org.ost.platform.core.validation.ValidRange;
import org.ost.platform.user.model.Role;

import java.time.Instant;
import java.util.Set;

/** User list filter; the created, updated and id windows are validated so each start is never after its end. */
@FieldNameConstants
@Data
@AllArgsConstructor
@NoArgsConstructor
@Builder(toBuilder = true)
@ValidRange(start = "createdAtStart", end = "createdAtEnd", message = "createdAtStart must not be after createdAtEnd")
@ValidRange(start = "updatedAtStart", end = "updatedAtEnd", message = "updatedAtStart must not be after updatedAtEnd")
@ValidRange(start = "startId",        end = "endId",        message = "startId must not be greater than endId")
public class UserFilterDto {

    public static final int NAME_MAX_LENGTH = 255;

    @Size(max = NAME_MAX_LENGTH, message = "Name must not exceed 255 characters")
    private String name;
    @Size(max = 255, message = "Email must not exceed 255 characters")
    private String email;
    private Set<Role> roles;
    private Instant createdAtStart;
    private Instant createdAtEnd;
    private Instant updatedAtStart;
    private Instant updatedAtEnd;

    @Min(value = 0, message = "Start ID must be non-negative (>= {value}).")
    private Long startId;
    @Min(value = 0, message = "End ID must be non-negative (>= {value}).")
    private Long endId;

    public static UserFilterDto empty() {
        return new UserFilterDto();
    }
}
