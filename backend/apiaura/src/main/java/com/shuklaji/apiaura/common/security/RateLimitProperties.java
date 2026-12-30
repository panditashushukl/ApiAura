package com.shuklaji.apiaura.common.security;

import jakarta.validation.constraints.Min;
import lombok.Getter;
import lombok.Setter;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;

/**
 * Externalized configuration for API rate limiting and abuse protection.
 */
@Getter
@Setter
@Validated
@ConfigurationProperties(prefix = "security.rate-limit")
public class RateLimitProperties {

    private boolean enabled = true;

    @Min(1)
    private int authRequestsPerMinute = 30;

    @Min(1)
    private int aiRequestsPerMinute = 40;

    @Min(1)
    private int executionRequestsPerMinute = 60;

    @Min(1)
    private int defaultRequestsPerMinute = 240;

    @Min(100)
    private int maxBuckets = 10_000;
}
