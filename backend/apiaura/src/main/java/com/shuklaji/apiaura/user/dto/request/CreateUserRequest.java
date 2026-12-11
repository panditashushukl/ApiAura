package com.shuklaji.apiaura.user.dto.request;

import com.shuklaji.apiaura.common.enums.UserStatus;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.Getter;
import lombok.Setter;

import java.util.List;
import java.util.UUID;

/**
 * Administrative request payload for creating a platform user and initial organization/role bindings.
 */
@Getter
@Setter
public class CreateUserRequest {

    @NotBlank(message = "Name is required")
    @Size(min = 2, max = 100, message = "Name must be between 2 and 100 characters")
    private String name;

    @NotBlank(message = "Email is required")
    @Email(message = "Invalid email format")
    @Size(max = 255, message = "Email must not exceed 255 characters")
    private String email;

    @NotBlank(message = "Password is required")
    @Size(min = 6, max = 100, message = "Password must be between 6 and 100 characters")
    private String password;

    @Size(max = 30, message = "Mobile number must not exceed 30 characters")
    private String mobileNumber;

    private UserStatus status;

    private UUID organizationId;

    private List<UUID> organizationIds;

    private UUID roleId;

    private List<UUID> roleIds;
}
