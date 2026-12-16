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
 * Externalized configuration for LangGraph4j / Google Gemini AI orchestration.
 */
@Getter
@Setter
@Validated
@ConfigurationProperties(prefix = "security.ai")
public class AiProperties {

    private Gemini gemini = new Gemini();

    @Min(1)
    @Max(20)
    private int maxIterations = 8;

    @Positive
    private long requestTimeoutSeconds = 45L;

    @Getter
    @Setter
    public static class Gemini {
        private String apiKey = "";

        @NotBlank
        private String model = "gemini-flash-latest";

        private double temperature = 0.2;

        @Positive
        private int maxOutputTokens = 4096;

        public boolean isConfigured() {
            return apiKey != null && !apiKey.isBlank();
        }
    }
}
