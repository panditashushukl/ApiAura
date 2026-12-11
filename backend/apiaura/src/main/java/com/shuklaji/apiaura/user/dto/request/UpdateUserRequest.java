package com.shuklaji.apiaura.user.dto.request;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.Size;
import lombok.Getter;
import lombok.Setter;

import java.util.List;
import java.util.UUID;

/**
 * Administrative request payload for updating user metadata, organization memberships, and roles.
 */
@Getter
@Setter
public class UpdateUserRequest {

    @Size(min = 2, max = 100, message = "Name must be between 2 and 100 characters")
    private String name;

    @Email(message = "Invalid email format")
    @Size(max = 255, message = "Email must not exceed 255 characters")
    private String email;

    @Size(max = 30, message = "Mobile number must not exceed 30 characters")
    private String mobileNumber;

    private UUID organizationId;

    private List<UUID> organizationIds;

    private Boolean clearOrganization;

    private List<UUID> roleIds;
}
