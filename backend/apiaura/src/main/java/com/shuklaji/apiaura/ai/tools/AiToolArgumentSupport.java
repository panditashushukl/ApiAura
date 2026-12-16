package com.shuklaji.apiaura.ai.tools;

import com.shuklaji.apiaura.common.exception.BadRequestException;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import tools.jackson.core.type.TypeReference;
import tools.jackson.databind.ObjectMapper;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Shared argument parsing and type-safe extraction helpers for AI tools.
 */
@Component
@RequiredArgsConstructor
public class AiToolArgumentSupport {

    private final ObjectMapper objectMapper;

    public Map<String, Object> parseArguments(String rawJson) {
        if (rawJson == null || rawJson.isBlank()) {
            return new LinkedHashMap<>();
        }
        try {
            Map<String, Object> parsed = objectMapper.readValue(rawJson, new TypeReference<>() {});
            return parsed != null ? new LinkedHashMap<>(parsed) : new LinkedHashMap<>();
        } catch (Exception ex) {
            throw new BadRequestException("Invalid tool JSON arguments: " + ex.getMessage());
        }
    }

    public String toJson(Object value) {
        try {
            return objectMapper.writeValueAsString(value);
        } catch (Exception ex) {
            return String.valueOf(value);
        }
    }

    public Map<String, Object> toJsonSafeMap(Map<String, Object> value) {
        if (value == null || value.isEmpty()) {
            return new LinkedHashMap<>();
        }
        try {
            String json = objectMapper.writeValueAsString(value);
            Map<String, Object> safe = objectMapper.readValue(json, new TypeReference<>() {});
            return safe != null ? safe : new LinkedHashMap<>();
        } catch (Exception ex) {
            return new LinkedHashMap<>(value);
        }
    }

    public String reqString(Map<String, Object> args, String key) {
        String val = optString(args, key);
        if (val == null || val.isBlank()) {
            throw new BadRequestException("Missing required tool argument: " + key);
        }
        return val.trim();
    }

    public String optString(Map<String, Object> args, String key) {
        if (args == null) return null;
        Object val = args.get(key);
        return val != null ? String.valueOf(val) : null;
    }

    public UUID reqUuid(Map<String, Object> args, String key) {
        String raw = reqString(args, key);
        try {
            return UUID.fromString(raw);
        } catch (IllegalArgumentException ex) {
            throw new BadRequestException("Invalid UUID for argument '" + key + "': " + raw);
        }
    }

    public UUID optUuid(Map<String, Object> args, String key) {
        String raw = optString(args, key);
        if (raw == null || raw.isBlank()) {
            return null;
        }
        try {
            return UUID.fromString(raw.trim());
        } catch (IllegalArgumentException ex) {
            throw new BadRequestException("Invalid UUID for argument '" + key + "': " + raw);
        }
    }

    public Integer optInt(Map<String, Object> args, String key) {
        if (args == null || args.get(key) == null) {
            return null;
        }
        Object val = args.get(key);
        if (val instanceof Number n) {
            return n.intValue();
        }
        try {
            return Integer.parseInt(String.valueOf(val).trim());
        } catch (NumberFormatException ex) {
            throw new BadRequestException("Invalid integer for argument '" + key + "': " + val);
        }
    }

    public Boolean optBoolean(Map<String, Object> args, String key) {
        if (args == null || args.get(key) == null) {
            return null;
        }
        Object val = args.get(key);
        if (val instanceof Boolean b) {
            return b;
        }
        return Boolean.parseBoolean(String.valueOf(val).trim());
    }

    public Map<String, String> optStringMap(Map<String, Object> args, String key) {
        if (args == null || args.get(key) == null) {
            return null;
        }
        Object raw = args.get(key);
        if (raw instanceof Map<?, ?> m) {
            Map<String, String> out = new LinkedHashMap<>();
            m.forEach((k, v) -> {
                if (k != null && v != null) {
                    out.put(String.valueOf(k), String.valueOf(v));
                }
            });
            return out;
        }
        return null;
    }

    public Map<String, Object> optObjectMap(Map<String, Object> args, String key) {
        if (args == null || args.get(key) == null) {
            return null;
        }
        Object raw = args.get(key);
        if (raw instanceof Map<?, ?> m) {
            Map<String, Object> out = new LinkedHashMap<>();
            m.forEach((k, v) -> {
                if (k != null) {
                    out.put(String.valueOf(k), v);
                }
            });
            return out;
        }
        return null;
    }

    public List<Map<String, Object>> optListOfMaps(Map<String, Object> args, String key) {
        if (args == null || args.get(key) == null) {
            return List.of();
        }
        Object raw = args.get(key);
        if (raw instanceof List<?> list) {
            List<Map<String, Object>> out = new ArrayList<>();
            for (Object item : list) {
                if (item instanceof Map<?, ?> m) {
                    Map<String, Object> copy = new LinkedHashMap<>();
                    m.forEach((k, v) -> {
                        if (k != null) {
                            copy.put(String.valueOf(k), v);
                        }
                    });
                    out.add(copy);
                }
            }
            return out;
        }
        return List.of();
    }
}
