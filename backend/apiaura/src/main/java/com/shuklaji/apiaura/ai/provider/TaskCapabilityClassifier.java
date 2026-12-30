package com.shuklaji.apiaura.ai.provider;

import dev.langchain4j.data.message.AiMessage;
import dev.langchain4j.data.message.ChatMessage;
import dev.langchain4j.data.message.SystemMessage;
import dev.langchain4j.data.message.ToolExecutionResultMessage;
import dev.langchain4j.data.message.UserMessage;
import org.springframework.stereotype.Component;

import java.util.List;
import java.util.Locale;

/**
 * Zero-quota deterministic classifier mapping an incoming prompt & message history to a
 * {@link TaskCapability} and approximate token budget so the router selects the optimal
 * Groq or Google Gemini model without wasting free-tier tokens on meta-classification.
 */
@Component
public class TaskCapabilityClassifier {

    public record ClassificationResult(TaskCapability capability, int estimatedInputTokens, String reason) {
    }

    public ClassificationResult classify(List<ChatMessage> messages, boolean hasTools) {
        String latestUserText = extractLatestUserText(messages);
        String lower = latestUserText.toLowerCase(Locale.ROOT);
        int estimatedTokens = estimateTokens(messages);

        if (lower.contains("security") || lower.contains("vulnerab") || lower.contains("auth")
                || lower.contains("csrf") || lower.contains("xss") || lower.contains("injection")
                || lower.contains("ssrf") || lower.contains("rbac") || lower.contains("jwt")
                || lower.contains("owasp") || lower.contains("permission")) {
            return new ClassificationResult(TaskCapability.SECURITY_ANALYSIS, estimatedTokens, "Security keyword match");
        }
        if (lower.contains("test case") || lower.contains("test suite") || lower.contains("assertion")
                || lower.contains("unit test") || lower.contains("generate test") || lower.contains("aura.test")) {
            return new ClassificationResult(TaskCapability.TEST_GENERATION, estimatedTokens, "Testing task detected");
        }
        if (lower.contains("write script") || lower.contains("graaljs") || lower.contains("create script")
                || lower.contains("generate code") || lower.contains("implement") || lower.contains("refactor")) {
            return new ClassificationResult(TaskCapability.CODE_GENERATION, estimatedTokens, "Code generation detected");
        }
        if (lower.contains("analyze") && (lower.contains("code") || lower.contains("architecture") || lower.contains("latency") || lower.contains("debug") || lower.contains("root cause"))) {
            return new ClassificationResult(TaskCapability.CODE_ANALYSIS, estimatedTokens, "Complex code/root-cause analysis");
        }
        if (lower.contains("explain") && (lower.contains("code") || lower.contains("script") || lower.contains("endpoint"))) {
            return new ClassificationResult(TaskCapability.CODE_EXPLANATION, estimatedTokens, "Code explanation request");
        }
        if (lower.contains("summarize") || lower.contains("summary") || lower.contains("overview") || lower.contains("list all")) {
            return new ClassificationResult(TaskCapability.SUMMARIZATION, estimatedTokens, "Lightweight summarization request");
        }
        if (lower.contains("classify") || lower.contains("intent") || lower.contains("categorize")) {
            return new ClassificationResult(TaskCapability.SIMPLE_CLASSIFICATION, estimatedTokens, "Simple classification task");
        }
        if (estimatedTokens > 24_000 || lower.contains("why did") || lower.contains("compare") || lower.contains("tradeoff") || lower.contains("design")) {
            return new ClassificationResult(TaskCapability.COMPLEX_REASONING, estimatedTokens, "Large context or multi-step reasoning");
        }
        if (hasTools && (lower.contains("create") || lower.contains("update") || lower.contains("delete")
                || lower.contains("run ") || lower.contains("execute") || lower.contains("workflow"))) {
            return new ClassificationResult(TaskCapability.TOOL_CALLING, estimatedTokens, "Tool execution workflow request");
        }
        if (lower.contains("api") || lower.contains("endpoint") || lower.contains("header") || lower.contains("response") || lower.contains("status")) {
            return new ClassificationResult(TaskCapability.API_ANALYSIS, estimatedTokens, "API inspection/analysis");
        }
        if (messages != null && messages.stream().anyMatch(m -> m instanceof ToolExecutionResultMessage)) {
            return new ClassificationResult(TaskCapability.FINAL_SYNTHESIS, estimatedTokens, "Post-tool synthesis turn");
        }
        if (latestUserText.length() < 40) {
            return new ClassificationResult(TaskCapability.INTENT_DETECTION, estimatedTokens, "Short conversational prompt");
        }
        return new ClassificationResult(TaskCapability.FINAL_SYNTHESIS, estimatedTokens, "General engineering synthesis");
    }

    public int estimateTokens(List<ChatMessage> messages) {
        if (messages == null || messages.isEmpty()) {
            return 0;
        }
        int totalChars = 0;
        for (ChatMessage msg : messages) {
            totalChars += switch (msg) {
                case UserMessage u -> u.singleText() != null ? u.singleText().length() : 0;
                case SystemMessage s -> s.text() != null ? s.text().length() : 0;
                case AiMessage a -> a.text() != null ? a.text().length() : 0;
                case ToolExecutionResultMessage t -> t.text() != null ? t.text().length() : 0;
                default -> 80;
            };
        }
        // Approximate 4 characters per token plus small tool-spec overhead
        return Math.max(16, (totalChars / 4) + 120);
    }

    private String extractLatestUserText(List<ChatMessage> messages) {
        if (messages == null) return "";
        for (int i = messages.size() - 1; i >= 0; i--) {
            if (messages.get(i) instanceof UserMessage um && um.singleText() != null) {
                return um.singleText();
            }
        }
        return "";
    }
}
