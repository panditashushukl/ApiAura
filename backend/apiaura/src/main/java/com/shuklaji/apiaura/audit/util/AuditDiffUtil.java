package com.shuklaji.apiaura.audit.util;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.regex.Pattern;

/**
 * Computes field-level diffs between entity snapshots while redacting sensitive credentials.
 */
public final class AuditDiffUtil {

    private static final String REDACTED = "***REDACTED***";
    private static final Pattern SENSITIVE_KEY_PATTERN = Pattern.compile(
            "(?i).*(password|passwd|secret|token|api[_-]?key|authorization|cookie|private[_-]?key|credential).*"
    );

    private AuditDiffUtil() {
    }

    public static Map<String, Object> redact(Map<String, Object> source) {
        if (source == null) {
            return null;
        }
        Map<String, Object> copy = new LinkedHashMap<>();
        for (Map.Entry<String, Object> entry : source.entrySet()) {
            String key = entry.getKey();
            Object val = entry.getValue();
            if (key != null && isSensitiveKey(key) && val != null) {
                copy.put(key, REDACTED);
            } else if (val instanceof Map<?, ?> nestedMap) {
                copy.put(key, redactWildcardMap(nestedMap));
            } else {
                copy.put(key, val);
            }
        }
        return copy;
    }

    public static List<Map<String, Object>> computeDiff(
            Map<String, Object> before,
            Map<String, Object> after
    ) {
        List<Map<String, Object>> diffs = new ArrayList<>();
        if (before == null && after == null) {
            return diffs;
        }
        Map<String, Object> safeBefore = before != null ? before : Map.of();
        Map<String, Object> safeAfter = after != null ? after : Map.of();
        collectDiffs("", safeBefore, safeAfter, diffs);
        return diffs;
    }

    private static void collectDiffs(
            String prefix,
            Map<String, Object> before,
            Map<String, Object> after,
            List<Map<String, Object>> diffs
    ) {
        Set<String> allKeys = new LinkedHashSet<>();
        allKeys.addAll(before.keySet());
        allKeys.addAll(after.keySet());

        for (String key : allKeys) {
            String fieldPath = prefix.isEmpty() ? key : prefix + "." + key;
            Object oldVal = before.get(key);
            Object newVal = after.get(key);

            if (oldVal instanceof Map<?, ?> oldMap && newVal instanceof Map<?, ?> newMap) {
                collectDiffs(fieldPath, toStringKeyMap(oldMap), toStringKeyMap(newMap), diffs);
            } else if (!Objects.equals(oldVal, newVal)) {
                Map<String, Object> entry = new LinkedHashMap<>();
                entry.put("field", fieldPath);
                entry.put("oldValue", oldVal);
                entry.put("newValue", newVal);
                diffs.add(entry);
            }
        }
    }

    private static Map<String, Object> redactWildcardMap(Map<?, ?> raw) {
        Map<String, Object> out = new LinkedHashMap<>();
        raw.forEach((k, v) -> {
            String key = String.valueOf(k);
            if (isSensitiveKey(key) && v != null) {
                out.put(key, REDACTED);
            } else if (v instanceof Map<?, ?> nested) {
                out.put(key, redactWildcardMap(nested));
            } else {
                out.put(key, v);
            }
        });
        return out;
    }

    private static Map<String, Object> toStringKeyMap(Map<?, ?> raw) {
        Map<String, Object> out = new LinkedHashMap<>();
        raw.forEach((k, v) -> out.put(String.valueOf(k), v));
        return out;
    }

    private static boolean isSensitiveKey(String key) {
        return SENSITIVE_KEY_PATTERN.matcher(key.toLowerCase(Locale.ROOT)).matches();
    }
}
