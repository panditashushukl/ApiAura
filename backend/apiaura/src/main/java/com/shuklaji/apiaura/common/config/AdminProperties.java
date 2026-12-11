package com.shuklaji.apiaura.common.config;

import lombok.Getter;
import lombok.Setter;
import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * Externalized configuration properties for automatic Super Administrator bootstrap seeding.
 */
@Getter
@Setter
@ConfigurationProperties(prefix = "security.admin")
public class AdminProperties {

    private boolean autoSeed = true;

    private String email;

    private String password;

    private String name = "System Admin";

    private String roleCode = "ADMIN";

    private String roleName = "Administrator";

    private String organizationName = "ApiAura";

    private String organizationSlug = "apiaura";
}
