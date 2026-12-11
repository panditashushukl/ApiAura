package com.shuklaji.apiaura.organization.dto.request;

import com.shuklaji.apiaura.common.enums.OrganizationMemberStatus;
import lombok.Getter;
import lombok.Setter;

/**
 * Request payload for updating an organization membership's status or default-org preference.
 */
@Getter
@Setter
public class UpdateOrganizationMemberRequest {

    private OrganizationMemberStatus status;

    private Boolean defaultOrganization;
}
