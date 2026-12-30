package com.shuklaji.apiaura.ai.provider;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import dev.langchain4j.agent.tool.ToolExecutionRequest;
import dev.langchain4j.agent.tool.ToolSpecification;
import dev.langchain4j.data.message.AiMessage;
import dev.langchain4j.data.message.ChatMessage;
import dev.langchain4j.data.message.SystemMessage;
import dev.langchain4j.data.message.ToolExecutionResultMessage;
import dev.langchain4j.data.message.UserMessage;
import dev.langchain4j.model.chat.request.ChatRequest;
import dev.langchain4j.model.chat.request.json.JsonArraySchema;
import dev.langchain4j.model.chat.request.json.JsonBooleanSchema;
import dev.langchain4j.model.chat.request.json.JsonEnumSchema;
import dev.langchain4j.model.chat.request.json.JsonIntegerSchema;
import dev.langchain4j.model.chat.request.json.JsonNumberSchema;
import dev.langchain4j.model.chat.request.json.JsonObjectSchema;
import dev.langchain4j.model.chat.request.json.JsonSchemaElement;
import dev.langchain4j.model.chat.request.json.JsonStringSchema;
import dev.langchain4j.model.chat.response.ChatResponse;
import dev.langchain4j.model.output.TokenUsage;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Translates LangChain4j {@link ChatRequest} / {@link ChatResponse} objects to and from
 * Groq's official OpenAI-compatible {@code /chat/completions} JSON wire format using Jackson 2.
 */
final class GroqRequestMapper {

    static final ObjectMapper MAPPER = new ObjectMapper();

    private GroqRequestMapper() {
    }

    static String toJsonBody(
            String modelId,
            double temperature,
            int maxOutputTokens,
            ChatRequest request,
            boolean stream
    ) throws Exception {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("model", modelId);
        body.put("temperature", temperature);
        body.put("max_tokens", maxOutputTokens);
        body.put("stream", stream);
        if (stream) {
            body.put("stream_options", Map.of("include_usage", true));
        }

        List<Map<String, Object>> messages = new ArrayList<>();
        for (ChatMessage msg : request.messages()) {
            messages.add(mapMessage(msg));
        }
        body.put("messages", messages);

        List<ToolSpecification> specs = request.toolSpecifications();
        if (specs != null && !specs.isEmpty()) {
            List<Map<String, Object>> tools = new ArrayList<>();
            for (ToolSpecification spec : specs) {
                Map<String, Object> fn = new LinkedHashMap<>();
                fn.put("name", spec.name());
                if (spec.description() != null && !spec.description().isBlank()) {
                    fn.put("description", spec.description());
                }
                if (spec.parameters() != null) {
                    fn.put("parameters", mapSchemaElement(spec.parameters()));
                } else {
                    fn.put("parameters", Map.of("type", "object", "properties", Map.of()));
                }
                tools.add(Map.of("type", "function", "function", fn));
            }
            body.put("tools", tools);
            body.put("tool_choice", "auto");
        }

        return MAPPER.writeValueAsString(body);
    }

    static ChatResponse parseCompletionResponse(String responseBody) throws Exception {
        JsonNode root = MAPPER.readTree(responseBody);
        JsonNode choices = root.path("choices");
        if (!choices.isArray() || choices.isEmpty()) {
            throw new IllegalStateException("Groq response contained no choices");
        }
        JsonNode messageNode = choices.get(0).path("message");
        String content = messageNode.path("content").isTextual() ? messageNode.path("content").asText() : "";

        List<ToolExecutionRequest> toolRequests = new ArrayList<>();
        JsonNode toolCalls = messageNode.path("tool_calls");
        if (toolCalls.isArray()) {
            for (JsonNode tc : toolCalls) {
                JsonNode fn = tc.path("function");
                toolRequests.add(ToolExecutionRequest.builder()
                        .id(tc.path("id").asText("call_" + toolRequests.size()))
                        .name(fn.path("name").asText(""))
                        .arguments(fn.path("arguments").asText("{}"))
                        .build());
            }
        }

        AiMessage aiMessage = toolRequests.isEmpty()
                ? AiMessage.from(content)
                : AiMessage.from(content, toolRequests);

        TokenUsage tokenUsage = parseTokenUsage(root.path("usage"));
        return ChatResponse.builder()
                .aiMessage(aiMessage)
                .tokenUsage(tokenUsage)
                .build();
    }

    static TokenUsage parseTokenUsage(JsonNode usageNode) {
        if (usageNode == null || usageNode.isMissingNode() || usageNode.isNull()) {
            return null;
        }
        int prompt = usageNode.path("prompt_tokens").asInt(0);
        int completion = usageNode.path("completion_tokens").asInt(0);
        int total = usageNode.path("total_tokens").asInt(prompt + completion);
        return new TokenUsage(prompt, completion, total);
    }

    private static Map<String, Object> mapMessage(ChatMessage msg) {
        Map<String, Object> m = new LinkedHashMap<>();
        if (msg instanceof SystemMessage sys) {
            m.put("role", "system");
            m.put("content", sys.text() != null ? sys.text() : "");
        } else if (msg instanceof UserMessage user) {
            m.put("role", "user");
            m.put("content", user.singleText() != null ? user.singleText() : "");
        } else if (msg instanceof AiMessage ai) {
            m.put("role", "assistant");
            m.put("content", ai.text() != null ? ai.text() : "");
            if (ai.hasToolExecutionRequests()) {
                List<Map<String, Object>> calls = new ArrayList<>();
                for (ToolExecutionRequest req : ai.toolExecutionRequests()) {
                    calls.add(Map.of(
                            "id", req.id() != null ? req.id() : "call_0",
                            "type", "function",
                            "function", Map.of(
                                    "name", req.name(),
                                    "arguments", req.arguments() != null ? req.arguments() : "{}"
                            )
                    ));
                }
                m.put("tool_calls", calls);
            }
        } else if (msg instanceof ToolExecutionResultMessage tool) {
            m.put("role", "tool");
            m.put("tool_call_id", tool.id() != null ? tool.id() : "call_0");
            m.put("name", tool.toolName() != null ? tool.toolName() : "tool");
            m.put("content", tool.text() != null ? tool.text() : "{}");
        } else {
            m.put("role", "user");
            m.put("content", msg.toString());
        }
        return m;
    }

    private static Map<String, Object> mapSchemaElement(JsonSchemaElement element) {
        Map<String, Object> schema = new LinkedHashMap<>();
        if (element instanceof JsonObjectSchema obj) {
            schema.put("type", "object");
            if (obj.description() != null) schema.put("description", obj.description());
            Map<String, Object> props = new LinkedHashMap<>();
            if (obj.properties() != null) {
                obj.properties().forEach((k, v) -> props.put(k, mapSchemaElement(v)));
            }
            schema.put("properties", props);
            if (obj.required() != null && !obj.required().isEmpty()) {
                schema.put("required", obj.required());
            }
        } else if (element instanceof JsonStringSchema str) {
            schema.put("type", "string");
            if (str.description() != null) schema.put("description", str.description());
        } else if (element instanceof JsonIntegerSchema i) {
            schema.put("type", "integer");
            if (i.description() != null) schema.put("description", i.description());
        } else if (element instanceof JsonNumberSchema n) {
            schema.put("type", "number");
            if (n.description() != null) schema.put("description", n.description());
        } else if (element instanceof JsonBooleanSchema b) {
            schema.put("type", "boolean");
            if (b.description() != null) schema.put("description", b.description());
        } else if (element instanceof JsonEnumSchema e) {
            schema.put("type", "string");
            if (e.description() != null) schema.put("description", e.description());
            schema.put("enum", e.enumValues());
        } else if (element instanceof JsonArraySchema arr) {
            schema.put("type", "array");
            if (arr.description() != null) schema.put("description", arr.description());
            if (arr.items() != null) schema.put("items", mapSchemaElement(arr.items()));
        } else {
            schema.put("type", "string");
        }
        return schema;
    }

    static Map<String, Object> parseJsonObjectSafe(String raw) {
        if (raw == null || raw.isBlank()) return Map.of();
        try {
            return MAPPER.readValue(raw, new TypeReference<>() {});
        } catch (Exception ignored) {
            return Map.of();
        }
    }
}
