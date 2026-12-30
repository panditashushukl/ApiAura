package com.shuklaji.apiaura.ai.provider;

import com.shuklaji.apiaura.ai.config.AiProperties;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.EnumSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

/**
 * Centralized, externalized Model & Capability Registry covering Groq and Google Gemini.
 * Model identifiers are read from {@link AiProperties} so changing models never requires code edits.
 */
@Component
@RequiredArgsConstructor
public class ModelRegistry {

    private final AiProperties aiProperties;

    public List<ModelDescriptor> allModels() {
        List<ModelDescriptor> models = new ArrayList<>();
        Map<String, ModelDescriptor> deduped = new LinkedHashMap<>();

        AiProperties.Groq groq = aiProperties.getGroq();
        if (groq != null) {
            boolean groqEnabled = groq.isEnabled() && groq.isConfigured();
            // Fast Groq model for classification, intent detection, summarization, lightweight analysis
            ModelDescriptor groqFast = new ModelDescriptor(
                    LlmProviderType.GROQ,
                    groq.getFastModel(),
                    "Groq Fast (" + groq.getFastModel() + ")",
                    128_000,
                    Math.min(groq.getMaxOutputTokens(), 8_192),
                    72,
                    68,
                    "FAST",
                    true,
                    true,
                    true,
                    groq.isFreeTier(),
                    groqEnabled,
                    EnumSet.of(
                            TaskCapability.SIMPLE_CLASSIFICATION,
                            TaskCapability.INTENT_DETECTION,
                            TaskCapability.SUMMARIZATION,
                            TaskCapability.API_ANALYSIS,
                            TaskCapability.TEST_GENERATION,
                            TaskCapability.CODE_EXPLANATION,
                            TaskCapability.TOOL_CALLING
                    )
            );
            deduped.put(groqFast.qualifiedName(), groqFast);

            // Capable Groq model for coding, tool calling, API analysis, synthesis fallback
            ModelDescriptor groqMain = new ModelDescriptor(
                    LlmProviderType.GROQ,
                    groq.getModel(),
                    "Groq Primary (" + groq.getModel() + ")",
                    128_000,
                    groq.getMaxOutputTokens(),
                    88,
                    84,
                    "FAST",
                    true,
                    true,
                    true,
                    groq.isFreeTier(),
                    groqEnabled,
                    EnumSet.of(
                            TaskCapability.SIMPLE_CLASSIFICATION,
                            TaskCapability.INTENT_DETECTION,
                            TaskCapability.SUMMARIZATION,
                            TaskCapability.CODE_EXPLANATION,
                            TaskCapability.CODE_ANALYSIS,
                            TaskCapability.CODE_GENERATION,
                            TaskCapability.SECURITY_ANALYSIS,
                            TaskCapability.TEST_GENERATION,
                            TaskCapability.API_ANALYSIS,
                            TaskCapability.TOOL_CALLING,
                            TaskCapability.FINAL_SYNTHESIS,
                            TaskCapability.COMPLEX_REASONING
                    )
            );
            deduped.put(groqMain.qualifiedName(), groqMain);
        }

        AiProperties.Gemini gemini = aiProperties.getGemini();
        if (gemini != null) {
            boolean geminiEnabled = gemini.isEnabled() && gemini.isConfigured();
            // Primary Gemini model for reasoning, synthesis, large context, code & security analysis
            ModelDescriptor geminiMain = new ModelDescriptor(
                    LlmProviderType.GEMINI,
                    gemini.getModel(),
                    "Gemini Primary (" + gemini.getModel() + ")",
                    1_000_000,
                    gemini.getMaxOutputTokens(),
                    90,
                    90,
                    "BALANCED",
                    true,
                    true,
                    true,
                    gemini.isFreeTier(),
                    geminiEnabled,
                    EnumSet.allOf(TaskCapability.class)
            );
            deduped.put(geminiMain.qualifiedName(), geminiMain);

            // Dedicated reasoning/analysis Gemini model (if distinct from primary)
            if (gemini.getReasoningModel() != null && !gemini.getReasoningModel().isBlank()) {
                ModelDescriptor geminiReasoning = new ModelDescriptor(
                        LlmProviderType.GEMINI,
                        gemini.getReasoningModel(),
                        "Gemini Reasoning (" + gemini.getReasoningModel() + ")",
                        1_000_000,
                        gemini.getMaxOutputTokens(),
                        92,
                        94,
                        "DEEP",
                        true,
                        true,
                        true,
                        gemini.isFreeTier(),
                        geminiEnabled,
                        Set.of(
                                TaskCapability.CODE_EXPLANATION,
                                TaskCapability.CODE_ANALYSIS,
                                TaskCapability.CODE_GENERATION,
                                TaskCapability.SECURITY_ANALYSIS,
                                TaskCapability.TEST_GENERATION,
                                TaskCapability.API_ANALYSIS,
                                TaskCapability.TOOL_CALLING,
                                TaskCapability.FINAL_SYNTHESIS,
                                TaskCapability.COMPLEX_REASONING
                        )
                );
                deduped.putIfAbsent(geminiReasoning.qualifiedName(), geminiReasoning);
            }
        }

        models.addAll(deduped.values());
        return models;
    }

    public List<ModelDescriptor> eligibleModels(
            TaskCapability capability,
            boolean requireToolCalling,
            boolean requireStreaming,
            boolean requireStructuredOutput,
            int estimatedInputTokens
    ) {
        boolean freeTierOnly = aiProperties.isFreeTierOnly();
        return allModels().stream()
                .filter(ModelDescriptor::enabled)
                .filter(m -> !freeTierOnly || m.freeTier())
                .filter(m -> m.supports(capability))
                .filter(m -> !requireToolCalling || m.toolCalling())
                .filter(m -> !requireStreaming || m.streaming())
                .filter(m -> !requireStructuredOutput || m.structuredOutput())
                .filter(m -> estimatedInputTokens <= m.contextWindow())
                .toList();
    }

    public Optional<ModelDescriptor> findByQualifiedName(String qualifiedName) {
        return allModels().stream()
                .filter(m -> m.qualifiedName().equalsIgnoreCase(qualifiedName))
                .findFirst();
    }

    public boolean isFreeTierOnly() {
        return aiProperties.isFreeTierOnly();
    }
}
