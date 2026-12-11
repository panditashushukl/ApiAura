package com.shuklaji.apiaura.organization.dto.request;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import lombok.Getter;
import lombok.Setter;

/**
 * Request payload for creating a multi-tenant organization.
 */
@Getter
@Setter
public class CreateOrganizationRequest {

    @NotBlank(message = "Organization name is required")
    @Size(min = 2, max = 150, message = "Organization name must be between 2 and 150 characters")
    private String name;

    @Size(max = 200, message = "Legal name must not exceed 200 characters")
    private String legalName;

    @NotBlank(message = "Organization slug is required")
    @Size(min = 2, max = 150, message = "Organization slug must be between 2 and 150 characters")
    @Pattern(
            regexp = "^[a-zA-Z0-9-]+$",
            message = "Slug may only contain alphanumeric characters and hyphens"
    )
    private String slug;

    @Size(max = 1000)
    private String description;

    @Email(message = "Invalid organization email format")
    @Size(max = 255)
    private String email;

    @Size(max = 30)
    private String phone;

    @Size(max = 255)
    private String websiteUrl;

    @Size(max = 500)
    private String logoUrl;

    @Size(max = 100)
    private String industry;

    @Size(max = 30)
    private String companySize;

    @Size(max = 100)
    private String taxId;

    @Size(max = 100)
    private String registrationNumber;

    @Size(max = 255)
    private String addressLine1;

    @Size(max = 255)
    private String addressLine2;

    @Size(max = 100)
    private String city;

    @Size(max = 100)
    private String state;

    @Size(max = 20)
    private String postalCode;

    @Size(max = 100)
    private String country;

    @Size(max = 64)
    private String timezone;
}
