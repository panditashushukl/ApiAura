package com.shuklaji.apiaura.ai.graph;

import dev.langchain4j.data.message.ChatMessage;
import org.bsc.langgraph4j.state.AgentState;
import org.bsc.langgraph4j.state.Channel;
import org.bsc.langgraph4j.state.Channels;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * Strongly-typed LangGraph4j state schema persisted across checkpoints in PostgreSQL.
 */
public class AuraAgentState extends AgentState {

    public static final String MESSAGES = "messages";
    public static final String PROJECT_ID = "projectId";
    public static final String USER_ID = "userId";
    public static final String SESSION_ID = "sessionId";
    public static final String ENVIRONMENT_ID = "environmentId";
    public static final String FOCUS_API_ID = "focusApiId";
    public static final String LAST_EXECUTION_SUMMARY = "lastExecutionSummary";
    public static final String PROJECT_CONTEXT = "projectContext";
    public static final String ITERATION_COUNT = "iterationCount";
    public static final String GATE_DECISION = "gateDecision";
    public static final String PENDING_ACTION_IDS = "pendingActionIds";
    public static final String APPROVAL_DECISIONS = "approvalDecisions";
    public static final String FINAL_RESPONSE = "finalResponse";
    public static final String MODEL_NAME = "modelName";
    public static final String TOKEN_USAGE = "tokenUsage";

    public static final Map<String, Channel<?>> SCHEMA = Map.ofEntries(
            Map.entry(MESSAGES, Channels.appenderWithDuplicate(ArrayList::new)),
            Map.entry(PROJECT_ID, Channels.base(() -> "")),
            Map.entry(USER_ID, Channels.base(() -> "")),
            Map.entry(SESSION_ID, Channels.base(() -> "")),
            Map.entry(ENVIRONMENT_ID, Channels.base(() -> "")),
            Map.entry(FOCUS_API_ID, Channels.base(() -> "")),
            Map.entry(LAST_EXECUTION_SUMMARY, Channels.base(() -> "")),
            Map.entry(PROJECT_CONTEXT, Channels.base(() -> "")),
            Map.entry(ITERATION_COUNT, Channels.base(() -> 0)),
            Map.entry(GATE_DECISION, Channels.base(() -> "")),
            Map.entry(PENDING_ACTION_IDS, Channels.base(() -> new ArrayList<String>())),
            Map.entry(APPROVAL_DECISIONS, Channels.base(() -> new HashMap<String, Map<String, Object>>())),
            Map.entry(FINAL_RESPONSE, Channels.base(() -> "")),
            Map.entry(MODEL_NAME, Channels.base(() -> "")),
            Map.entry(TOKEN_USAGE, Channels.base(() -> 0))
    );

    public AuraAgentState(Map<String, Object> initData) {
        super(initData);
    }

    public List<ChatMessage> messages() {
        return this.<List<ChatMessage>>value(MESSAGES).orElseGet(List::of);
    }

    public String projectId() {
        return value(PROJECT_ID).map(String::valueOf).orElse("");
    }

    public String userId() {
        return value(USER_ID).map(String::valueOf).orElse("");
    }

    public String sessionId() {
        return value(SESSION_ID).map(String::valueOf).orElse("");
    }

    public Optional<String> environmentId() {
        return value(ENVIRONMENT_ID).map(String::valueOf).filter(s -> !s.isBlank());
    }

    public Optional<String> focusApiId() {
        return value(FOCUS_API_ID).map(String::valueOf).filter(s -> !s.isBlank());
    }

    public Optional<String> lastExecutionSummary() {
        return value(LAST_EXECUTION_SUMMARY).map(String::valueOf).filter(s -> !s.isBlank());
    }

    public String projectContext() {
        return value(PROJECT_CONTEXT).map(String::valueOf).orElse("");
    }

    public int iterationCount() {
        return this.<Number>value(ITERATION_COUNT).map(Number::intValue).orElse(0);
    }

    public String gateDecision() {
        return value(GATE_DECISION).map(String::valueOf).orElse("");
    }

    public List<String> pendingActionIds() {
        Optional<List<Object>> raw = value(PENDING_ACTION_IDS);
        if (raw.isEmpty()) {
            return List.of();
        }
        return raw.get().stream().map(String::valueOf).toList();
    }

    @SuppressWarnings("unchecked")
    public Map<String, Map<String, Object>> approvalDecisions() {
        return this.<Map<String, Map<String, Object>>>value(APPROVAL_DECISIONS).orElseGet(Map::of);
    }

    public String finalResponse() {
        return value(FINAL_RESPONSE).map(String::valueOf).orElse("");
    }

    public String modelName() {
        return value(MODEL_NAME).map(String::valueOf).orElse("");
    }

    public int tokenUsage() {
        return this.<Number>value(TOKEN_USAGE).map(Number::intValue).orElse(0);
    }
}
