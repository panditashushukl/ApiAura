package com.shuklaji.apiaura.audit.util;

import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

class AuditDiffUtilTest {

    @Test
    void shouldRedactSensitiveKeysRecursively() {
        Map<String, Object> input = Map.of(
                "url", "https://api.example.com",
                "authConfig", Map.of(
                        "type", "BEARER",
                        "token", "super-secret-jwt"
                ),
                "api_key", "my-api-key"
        );

        Map<String, Object> redacted = AuditDiffUtil.redact(input);

        assertThat(redacted.get("url")).isEqualTo("https://api.example.com");
        assertThat(redacted.get("api_key")).isEqualTo("***REDACTED***");
        @SuppressWarnings("unchecked")
        Map<String, Object> nested = (Map<String, Object>) redacted.get("authConfig");
        assertThat(nested.get("type")).isEqualTo("BEARER");
        assertThat(nested.get("token")).isEqualTo("***REDACTED***");
    }

    @Test
    void shouldComputeNestedFieldLevelDiffs() {
        Map<String, Object> before = Map.of(
                "name", "Get Users",
                "url", "http://localhost:8080/users",
                "authConfig", Map.of("type", "NONE")
        );
        Map<String, Object> after = Map.of(
                "name", "Get Users",
                "url", "https://api.prod.com/users",
                "authConfig", Map.of("type", "BEARER")
        );

        List<Map<String, Object>> diffs = AuditDiffUtil.computeDiff(before, after);

        assertThat(diffs).hasSize(2);
        assertThat(diffs).anySatisfy(d -> {
            assertThat(d.get("field")).isEqualTo("url");
            assertThat(d.get("oldValue")).isEqualTo("http://localhost:8080/users");
            assertThat(d.get("newValue")).isEqualTo("https://api.prod.com/users");
        });
        assertThat(diffs).anySatisfy(d -> {
            assertThat(d.get("field")).isEqualTo("authConfig.type");
            assertThat(d.get("oldValue")).isEqualTo("NONE");
            assertThat(d.get("newValue")).isEqualTo("BEARER");
        });
    }
}
