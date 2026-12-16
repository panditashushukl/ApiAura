package com.shuklaji.apiaura.ai.tools;

import java.util.Map;
import java.util.UUID;

public record AiToolExecutionOutcome(
        String resourceType,
        UUID resourceId,
        Map<String, Object> resultData,
        String summaryText
) {
}
