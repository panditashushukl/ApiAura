package com.shuklaji.apiaura.script.service;

import com.shuklaji.apiaura.script.entity.Script;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.json.JsonMapper;

import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ScriptExecutionServiceTest {

    private final ScriptExecutionService service = new ScriptExecutionService(JsonMapper.builder().build(), 150);

    @AfterEach
    void cleanup() {
        service.shutdown();
    }

    @Test
    void validatesJavaScriptSyntaxWithoutExecuting() {
        assertNull(service.validateJavaScriptSyntax("aura.test('ok', () => { if (aura.response.status !== 200) throw new Error('bad'); });"));
        assertNotNull(service.validateJavaScriptSyntax("function broken( {"));
    }

    @Test
    void enforcesTimeoutOnInfiniteLoopScripts() {
        Script infinite = new Script();
        infinite.setEnabled(true);
        infinite.setContent("while (true) {}");

        ScriptExecutionResult res = service.executeScripts(
                List.of(infinite),
                Map.of(),
                Map.of(),
                "GET",
                "https://example.com",
                200,
                "{}"
        );

        assertTrue(res.getLogs().stream().anyMatch(msg -> msg.toLowerCase().contains("timed out")));
    }
}
