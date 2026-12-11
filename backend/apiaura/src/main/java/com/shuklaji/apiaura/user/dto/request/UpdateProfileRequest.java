package com.shuklaji.apiaura.user.dto.request;

import jakarta.validation.constraints.Size;
import lombok.Getter;
import lombok.Setter;

import java.util.UUID;

/**
 * Self-service profile update payload for {@code PATCH /users/me}.
 * Restricts editable fields to prevent self-privilege or status escalation.
 */
@Getter
@Setter
public class UpdateProfileRequest {

    @Size(min = 2, max = 100, message = "Name must be between 2 and 100 characters")
    private String name;

    @Size(max = 30, message = "Mobile number must not exceed 30 characters")
    private String mobileNumber;

    /**
     * Switches the user's active/default organization among organizations they already belong to.
     */
    private UUID organizationId;
}
