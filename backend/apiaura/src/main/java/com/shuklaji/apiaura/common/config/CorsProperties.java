package com.shuklaji.apiaura.common.config;

import lombok.Getter;
import lombok.Setter;
import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * Externalized CORS settings bound from {@code security.cors.*}.
 */
@Getter
@Setter
@ConfigurationProperties(prefix = "security.cors")
public class CorsProperties {

    private String allowedOrigins = "";
}
