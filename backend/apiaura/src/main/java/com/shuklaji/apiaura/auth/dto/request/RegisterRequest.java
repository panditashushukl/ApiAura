package com.shuklaji.apiaura.auth.dto.request;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import lombok.Getter;
import lombok.Setter;

/**
 * Request payload for user self-registration.
 */
@Getter
@Setter
public class RegisterRequest {

    @NotBlank(message = "Name is required")
    @Size(min = 2, max = 100, message = "Name must be between 2 and 100 characters")
    private String name;

    @NotBlank(message = "Email is required")
    @Email(message = "Valid email address is required")
    @Size(max = 255, message = "Email must not exceed 255 characters")
    private String email;

    @NotBlank(message = "Password is required")
    @Size(min = 8, max = 100, message = "Password must be between 8 and 100 characters")
    private String password;

    @Size(max = 30, message = "Mobile number must not exceed 30 characters")
    private String mobileNumber;

    /**
     * Optional organization display name to provision a dedicated organization during registration.
     */
    @Size(min = 2, max = 150, message = "Organization name must be between 2 and 150 characters")
    private String organizationName;

    @Size(min = 2, max = 150, message = "Organization slug must be between 2 and 150 characters")
    @Pattern(
            regexp = "^[a-zA-Z0-9-]+$",
            message = "Organization slug may only contain alphanumeric characters and hyphens"
    )
    private String organizationSlug;
}
