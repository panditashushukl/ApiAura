package com.shuklaji.apiaura.ai.provider;

import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Deterministic grounding validator checking that UUIDs referenced in AI responses exist in the
 * loaded project snapshot, preventing fabricated resource references without wasting LLM quota.
 */
@Component
public class AiQualityValidator {

    private static final Pattern UUID_PATTERN = Pattern.compile(
            "\\b[0-9a-fA-F]{8}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{12}\\b"
    );

    public record ValidationReport(boolean grounded, List<String> unverifiedIds) {
    }

    public ValidationReport validateGrounding(String responseText, String projectContext) {
        if (responseText == null || responseText.isBlank()) {
            return new ValidationReport(true, List.of());
        }
        String ctx = projectContext != null ? projectContext.toLowerCase() : "";
        List<String> unverified = new ArrayList<>();
        Matcher matcher = UUID_PATTERN.matcher(responseText);
        while (matcher.find()) {
            String candidate = matcher.group().toLowerCase();
            if (!ctx.isEmpty() && !ctx.contains(candidate) && !unverified.contains(candidate)) {
                unverified.add(candidate);
            }
        }
        return new ValidationReport(unverified.isEmpty(), unverified);
    }
}
