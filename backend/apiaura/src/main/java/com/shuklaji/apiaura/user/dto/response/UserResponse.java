package com.shuklaji.apiaura.user.dto.response;

import com.shuklaji.apiaura.common.enums.UserStatus;
import lombok.Builder;
import lombok.Getter;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

/**
 * External API representation of a {@link com.shuklaji.apiaura.user.entity.User}
 * enriched with active organization context, memberships, roles, and permissions.
 */
@Getter
@Builder
public class UserResponse {

    @Getter
    @Builder
    public static class UserOrganizationInfo {
        private UUID id;
        private String name;
        private String slug;
    }

    private UUID id;
    private String name;
    private String email;
    private String mobileNumber;
    private UUID organizationId;
    private String organizationName;
    private String organizationSlug;
    private List<UserOrganizationInfo> organizations;
    private UserStatus status;
    private Instant lastLoginAt;
    private Instant createdAt;
    private Instant updatedAt;
    private List<String> roles;
    private List<String> permissions;
}
