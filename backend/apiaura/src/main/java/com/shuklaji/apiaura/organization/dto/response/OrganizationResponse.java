package com.shuklaji.apiaura.organization.dto.response;

import com.shuklaji.apiaura.common.enums.OrganizationStatus;
import com.shuklaji.apiaura.organization.entity.Organization;
import lombok.Builder;
import lombok.Getter;

import java.time.Instant;
import java.util.UUID;

/**
 * External API representation of an {@link Organization}.
 */
@Getter
@Builder
public class OrganizationResponse {

    private UUID id;
    private String name;
    private String legalName;
    private String slug;
    private String description;
    private String email;
    private String phone;
    private String websiteUrl;
    private String logoUrl;
    private String industry;
    private String companySize;
    private String taxId;
    private String registrationNumber;
    private String addressLine1;
    private String addressLine2;
    private String city;
    private String state;
    private String postalCode;
    private String country;
    private String timezone;
    private UUID ownerId;
    private OrganizationStatus status;
    private Instant createdAt;
    private Instant updatedAt;

    public static OrganizationResponse from(Organization organization) {
        return OrganizationResponse.builder()
                .id(organization.getId())
                .name(organization.getName())
                .legalName(organization.getLegalName())
                .slug(organization.getSlug())
                .description(organization.getDescription())
                .email(organization.getEmail())
                .phone(organization.getPhone())
                .websiteUrl(organization.getWebsiteUrl())
                .logoUrl(organization.getLogoUrl())
                .industry(organization.getIndustry())
                .companySize(organization.getCompanySize())
                .taxId(organization.getTaxId())
                .registrationNumber(organization.getRegistrationNumber())
                .addressLine1(organization.getAddressLine1())
                .addressLine2(organization.getAddressLine2())
                .city(organization.getCity())
                .state(organization.getState())
                .postalCode(organization.getPostalCode())
                .country(organization.getCountry())
                .timezone(organization.getTimezone())
                .ownerId(organization.getOwner() != null ? organization.getOwner().getId() : null)
                .status(organization.getStatus())
                .createdAt(organization.getCreatedAt())
                .updatedAt(organization.getUpdatedAt())
                .build();
    }
}
