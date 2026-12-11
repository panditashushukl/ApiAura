package com.shuklaji.apiaura.organization.dto.request;

import com.shuklaji.apiaura.common.enums.OrganizationMemberStatus;
import jakarta.validation.constraints.NotNull;
import lombok.Getter;
import lombok.Setter;

import java.util.List;
import java.util.UUID;

/**
 * Request payload for adding an existing user as a member of an organization.
 */
@Getter
@Setter
public class AddOrganizationMemberRequest {

    @NotNull(message = "userId is required")
    private UUID userId;

    private OrganizationMemberStatus status;

    private Boolean defaultOrganization;

    private List<UUID> roleIds;
}
