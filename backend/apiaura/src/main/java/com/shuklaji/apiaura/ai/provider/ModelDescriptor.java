package com.shuklaji.apiaura.ai.provider;

import java.util.Set;

/**
 * Immutable capability profile describing a configured model inside {@link ModelRegistry}.
 */
public record ModelDescriptor(
        LlmProviderType provider,
        String modelId,
        String displayName,
        int contextWindow,
        int maxOutputTokens,
        int codingScore,
        int reasoningScore,
        String latencyTier,
        boolean structuredOutput,
        boolean toolCalling,
        boolean streaming,
        boolean freeTier,
        boolean enabled,
        Set<TaskCapability> capabilities
) {
    public String qualifiedName() {
        return provider.name().toLowerCase() + ":" + modelId;
    }

    public boolean supports(TaskCapability capability) {
        return capabilities.contains(capability);
    }
}
