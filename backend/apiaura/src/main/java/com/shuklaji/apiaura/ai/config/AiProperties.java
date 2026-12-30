package com.shuklaji.apiaura.ai.config;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Positive;
import lombok.Getter;
import lombok.Setter;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;

/**
 * Externalized configuration for Dual-Provider (Groq + Google Gemini) Free-Tier-First
 * LangGraph4j AI orchestration.
 */
@Getter
@Setter
@Validated
@ConfigurationProperties(prefix = "security.ai")
public class AiProperties {

    private boolean freeTierOnly = true;

    private Groq groq = new Groq();

    private Gemini gemini = new Gemini();

    @Min(1)
    @Max(20)
    private int maxIterations = 8;

    @Positive
    private long requestTimeoutSeconds = 45L;

    @Min(0)
    @Max(5)
    private int maxRetriesPerModel = 2;

    @Min(1)
    @Max(20)
    private int circuitBreakerFailureThreshold = 3;

    @Min(5)
    @Max(600)
    private long circuitBreakerOpenSeconds = 60L;

    @Min(0)
    @Max(3600)
    private long cacheTtlSeconds = 300L;

    private boolean crossProviderValidationEnabled = false;

    @Getter
    @Setter
    public static class Groq {
        private boolean enabled = true;

        private String apiKey = "";

        @NotBlank
        private String baseUrl = "https://api.groq.com/openai/v1";

        @NotBlank
        private String model = "llama-3.3-70b-versatile";

        @NotBlank
        private String fastModel = "llama-3.1-8b-instant";

        private double temperature = 0.2;

        @Positive
        private int maxOutputTokens = 4096;

        private boolean freeTier = true;

        public boolean isConfigured() {
            return enabled && apiKey != null && !apiKey.isBlank();
        }
    }

    @Getter
    @Setter
    public static class Gemini {
        private boolean enabled = true;

        private String apiKey = "";

        @NotBlank
        private String model = "gemini-flash-latest";

        @NotBlank
        private String reasoningModel = "gemini-2.5-flash";

        private double temperature = 0.2;

        @Positive
        private int maxOutputTokens = 4096;

        private boolean freeTier = true;

        public boolean isConfigured() {
            return enabled && apiKey != null && !apiKey.isBlank();
        }
    }
}
