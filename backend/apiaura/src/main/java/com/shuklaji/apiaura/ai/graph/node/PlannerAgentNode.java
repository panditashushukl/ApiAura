package com.shuklaji.apiaura.ai.graph.node;

import com.shuklaji.apiaura.ai.config.AiProperties;
import com.shuklaji.apiaura.ai.config.AuraModelProvider;
import com.shuklaji.apiaura.ai.graph.AuraAgentState;
import com.shuklaji.apiaura.ai.tools.AiToolRegistry;
import dev.langchain4j.data.message.AiMessage;
import dev.langchain4j.data.message.ChatMessage;
import dev.langchain4j.data.message.ChatMessageType;
import dev.langchain4j.data.message.SystemMessage;
import dev.langchain4j.model.chat.ChatModel;
import dev.langchain4j.model.chat.StreamingChatModel;
import dev.langchain4j.model.chat.request.ChatRequest;
import dev.langchain4j.model.chat.response.ChatResponse;
import lombok.RequiredArgsConstructor;
import org.bsc.langgraph4j.RunnableConfig;
import org.bsc.langgraph4j.action.AsyncNodeActionWithConfig;
import org.bsc.langgraph4j.langchain4j.generators.StreamingChatGenerator;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;

/**
 * Calls Google Gemini (streaming or synchronous) with project context, message window, and registered tools.
 */
@Component
@RequiredArgsConstructor
public class PlannerAgentNode implements AsyncNodeActionWithConfig<AuraAgentState> {

    public static final String STREAM_TOKENS_METADATA = "streamTokens";
    private static final int MAX_HISTORY_MESSAGES = 20;

    private final AuraModelProvider modelProvider;
    private final AiToolRegistry toolRegistry;
    private final AiProperties aiProperties;

    @Override
    public CompletableFuture<Map<String, Object>> apply(AuraAgentState state, RunnableConfig config) {
        if (state.iterationCount() >= aiProperties.getMaxIterations()) {
            String msg = "Stopped after reaching the maximum reasoning step limit (" + aiProperties.getMaxIterations()
                    + "). Review the actions above or ask a follow-up question to continue.";
            return CompletableFuture.completedFuture(completeWithText(state, msg, 0));
        }

        UUID projectId = parseUuidSafe(state.projectId());
        UUID userId = parseUuidSafe(state.userId());
        UUID sessionId = parseUuidSafe(state.sessionId());

        Optional<ChatModel> syncOpt = modelProvider.chatModelFor(projectId, userId, sessionId, "planner_agent");
        if (syncOpt == null || syncOpt.isEmpty()) {
            syncOpt = modelProvider.chatModel();
        }
        Optional<StreamingChatModel> streamOpt = modelProvider.streamingChatModelFor(projectId, userId, sessionId, "planner_agent");
        if (streamOpt == null || streamOpt.isEmpty()) {
            streamOpt = modelProvider.streamingChatModel();
        }

        if (syncOpt.isEmpty() && streamOpt.isEmpty()) {
            String setupGuide = "No LLM provider is configured yet (`GROQ_API_KEY` and `GEMINI_API_KEY` are blank in backend configuration). "
                    + "Set `GROQ_API_KEY` and/or `GEMINI_API_KEY` in `backend/apiaura/.env` "
                    + "then restart the backend to enable dual-provider free-tier-first AI reasoning and tool execution.";
            return CompletableFuture.completedFuture(completeWithText(state, setupGuide, 0));
        }

        ChatRequest request = ChatRequest.builder()
                .messages(buildModelMessages(state))
                .toolSpecifications(toolRegistry.toolSpecifications())
                .build();

        boolean wantsStream = config != null
                && config.metadata(STREAM_TOKENS_METADATA).map(Boolean.TRUE::equals).orElse(false);

        if (wantsStream && streamOpt.isPresent()) {
            StreamingChatGenerator<AuraAgentState> generator = StreamingChatGenerator.<AuraAgentState>builder()
                    .startingNode("planner_agent")
                    .startingState(state)
                    .mapResult(chatResponse -> mapChatResponse(state, chatResponse))
                    .build();
            streamOpt.get().chat(request, generator.handler());
            return CompletableFuture.completedFuture(Map.of("_stream", generator));
        }

        ChatModel chatModel = syncOpt.orElseThrow(() -> new IllegalStateException("No ChatModel configured"));
        return CompletableFuture.supplyAsync(() -> mapChatResponse(state, chatModel.chat(request)));
    }

    private List<ChatMessage> buildModelMessages(AuraAgentState state) {
        List<ChatMessage> result = new ArrayList<>();
        result.add(SystemMessage.from(buildSystemPrompt(state.projectContext())));

        List<ChatMessage> history = state.messages();
        if (history.isEmpty()) {
            return result;
        }

        int start = Math.max(0, history.size() - MAX_HISTORY_MESSAGES);
        // Never orphan ToolExecutionResultMessage or tool-calling AiMessage at the start of the window
        while (start > 0) {
            ChatMessage first = history.get(start);
            if (first.type() == ChatMessageType.USER) {
                break;
            }
            start--;
        }
        result.addAll(history.subList(start, history.size()));
        return result;
    }

    private String buildSystemPrompt(String projectContext) {
        return """
                You are ApiAura Copilot, an enterprise API engineering, testing, scripting, and workflow assistant inside ApiAura.
                Rules you MUST strictly follow:
                1. Ground every answer in the active project context and tool outputs. NEVER fabricate UUIDs, URLs, or execution results.
                2. Before modifying or executing an API/workflow whose UUID is unknown, call `list_project_apis` or `list_workflows` first.
                3. Never invent or guess secret values. Reference variables using `{{variableName}}` syntax.
                4. When creating GraalJS scripts (`create_script`), use the sandboxed `aura` API (`aura.env.get/set`, `aura.request.setHeader`, `aura.response.status/body/json()`, `aura.test(name, fn)`).
                5. Mutating tools (MEDIUM risk) and live execution tools (HIGH risk) pause for explicit user confirmation before running. Explain concisely what you propose or what happened after execution.
                6. If a user rejects an action, acknowledge it respectfully and suggest alternatives if helpful.

                Active Project Snapshot:
                %s
                """.formatted(projectContext != null && !projectContext.isBlank() ? projectContext : "(no context loaded)");
    }

    private Map<String, Object> mapChatResponse(AuraAgentState state, ChatResponse response) {
        AiMessage aiMessage = response.aiMessage();
        int tokens = response.tokenUsage() != null && response.tokenUsage().totalTokenCount() != null
                ? response.tokenUsage().totalTokenCount()
                : 0;

        Map<String, Object> updates = new LinkedHashMap<>();
        updates.put(AuraAgentState.ITERATION_COUNT, state.iterationCount() + 1);
        updates.put(AuraAgentState.MODEL_NAME, modelProvider.modelName());
        updates.put(AuraAgentState.TOKEN_USAGE, state.tokenUsage() + tokens);

        if (aiMessage.hasToolExecutionRequests()) {
            updates.put(AuraAgentState.MESSAGES, List.of(aiMessage));
            updates.put(AuraAgentState.GATE_DECISION, "");
            updates.put(AuraAgentState.FINAL_RESPONSE, "");
        } else {
            String text = aiMessage.text() != null && !aiMessage.text().isBlank()
                    ? aiMessage.text()
                    : "Completed.";
            AiMessage normalized = text.equals(aiMessage.text()) ? aiMessage : AiMessage.from(text);
            updates.put(AuraAgentState.MESSAGES, List.of(normalized));
            updates.put(AuraAgentState.FINAL_RESPONSE, text);
            updates.put(AuraAgentState.GATE_DECISION, "DONE");
        }
        return updates;
    }

    private Map<String, Object> completeWithText(AuraAgentState state, String text, int tokens) {
        AiMessage msg = AiMessage.from(text);
        Map<String, Object> updates = new LinkedHashMap<>();
        updates.put(AuraAgentState.MESSAGES, List.of(msg));
        updates.put(AuraAgentState.FINAL_RESPONSE, text);
        updates.put(AuraAgentState.GATE_DECISION, "DONE");
        updates.put(AuraAgentState.MODEL_NAME, modelProvider.modelName());
        updates.put(AuraAgentState.TOKEN_USAGE, state.tokenUsage() + tokens);
        return updates;
    }

    private UUID parseUuidSafe(String raw) {
        if (raw == null || raw.isBlank()) {
            return null;
        }
        try {
            return UUID.fromString(raw);
        } catch (IllegalArgumentException ignored) {
            return null;
        }
    }
}
