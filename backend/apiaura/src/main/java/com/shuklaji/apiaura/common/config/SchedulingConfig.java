package com.shuklaji.apiaura.common.config;

import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.annotation.EnableScheduling;

/**
 * Enables background scheduled tasks such as expired refresh token pruning.
 */
@Configuration
@EnableScheduling
public class SchedulingConfig {
}
