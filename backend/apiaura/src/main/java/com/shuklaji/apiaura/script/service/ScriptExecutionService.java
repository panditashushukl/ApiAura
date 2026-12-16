package com.shuklaji.apiaura.script.service;

import com.shuklaji.apiaura.execution.dto.response.ScriptAssertionResult;
import com.shuklaji.apiaura.script.entity.Script;
import jakarta.annotation.PreDestroy;
import org.graalvm.polyglot.Context;
import org.graalvm.polyglot.HostAccess;
import org.graalvm.polyglot.PolyglotException;
import org.graalvm.polyglot.Value;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import tools.jackson.core.type.TypeReference;
import tools.jackson.databind.ObjectMapper;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.ScheduledFuture;
import java.util.concurrent.TimeUnit;

/**
 * Sandboxed GraalJS script runner for PRE_REQUEST and POST_RESPONSE scripts.
 */
@Service
public class ScriptExecutionService {

    private final ObjectMapper objectMapper;
    private final long maxExecutionTimeMs;
    private final ScheduledExecutorService watchdogExecutor = Executors.newSingleThreadScheduledExecutor(r -> {
        Thread t = new Thread(r, "graaljs-timeout-watchdog");
        t.setDaemon(true);
        return t;
    });

    @Autowired
    public ScriptExecutionService(
            ObjectMapper objectMapper,
            @org.springframework.beans.factory.annotation.Value("${security.scripting.max-execution-time-ms:1000}") long maxExecutionTimeMs
    ) {
        this.objectMapper = objectMapper;
        this.maxExecutionTimeMs = maxExecutionTimeMs > 0 ? maxExecutionTimeMs : 1000L;
    }

    @PreDestroy
    public void shutdown() {
        watchdogExecutor.shutdownNow();
    }

    public ScriptExecutionResult executeScripts(
            List<Script> scripts,
            Map<String, Object> variables,
            Map<String, String> headers,
            String method,
            String url,
            Integer statusCode,
            String responseBody
    ) {
        Map<String, Object> workingVars = new LinkedHashMap<>(variables != null ? variables : Map.of());
        Map<String, String> workingHeaders = new LinkedHashMap<>(headers != null ? headers : Map.of());
        List<String> logs = new ArrayList<>();
        List<ScriptAssertionResult> assertions = new ArrayList<>();

        if (scripts == null || scripts.isEmpty()) {
            return ScriptExecutionResult.builder()
                    .updatedVariables(workingVars)
                    .updatedHeaders(workingHeaders)
                    .logs(logs)
                    .assertions(assertions)
                    .build();
        }

        try (Context ctx = Context.newBuilder("js")
                .allowHostAccess(HostAccess.NONE)
                .allowIO(false)
                .allowCreateThread(false)
                .option("engine.WarnInterpreterOnly", "false")
                .build()) {

            ScheduledFuture<?> timeoutTask = watchdogExecutor.schedule(
                    () -> {
                        try {
                            ctx.close(true);
                        } catch (Exception ignored) {
                        }
                    },
                    maxExecutionTimeMs,
                    TimeUnit.MILLISECONDS
            );

            try {

            String envJson = objectMapper.writeValueAsString(workingVars);
            String headersJson = objectMapper.writeValueAsString(workingHeaders);
            String resBodyJson = objectMapper.writeValueAsString(responseBody != null ? responseBody : "");

            String bootstrap = """
                    const __env = %s;
                    const __headers = %s;
                    const __logs = [];
                    const __tests = [];
                    const __resBody = %s;
                    const aura = {
                      env: {
                        get: (k) => __env[k],
                        set: (k, v) => { __env[k] = v; }
                      },
                      request: {
                        method: %s,
                        url: %s,
                        headers: __headers,
                        setHeader: (k, v) => { __headers[k] = String(v); }
                      },
                      response: {
                        status: %s,
                        body: __resBody,
                        json: () => JSON.parse(__resBody)
                      },
                      log: (...args) => __logs.push(args.map(a => typeof a === 'object' ? JSON.stringify(a) : String(a)).join(' ')),
                      test: (name, fn) => {
                        try {
                          fn();
                          __tests.push({ name: String(name), passed: true, error: null });
                        } catch (e) {
                          __tests.push({ name: String(name), passed: false, error: e && e.message ? String(e.message) : String(e) });
                        }
                      }
                    };
                    const pm = aura;
                    const console = { log: aura.log, warn: aura.log, error: aura.log };
                    """.formatted(
                    envJson,
                    headersJson,
                    resBodyJson,
                    objectMapper.writeValueAsString(method != null ? method : "GET"),
                    objectMapper.writeValueAsString(url != null ? url : ""),
                    statusCode != null ? statusCode.toString() : "null"
            );

            ctx.eval("js", bootstrap);

            for (Script script : scripts) {
                if (!script.isEnabled() || script.getContent() == null || script.getContent().isBlank()) {
                    continue;
                }
                try {
                    ctx.eval("js", script.getContent());
                } catch (PolyglotException ex) {
                    if (ex.isCancelled()) {
                        logs.add("Script error: Script execution timed out after " + maxExecutionTimeMs + " ms");
                        break;
                    }
                    logs.add("Script error: " + ex.getMessage());
                } catch (Exception ex) {
                    logs.add("Script error: " + ex.getMessage());
                }
            }

            if (Thread.currentThread().isInterrupted()) {
                Thread.interrupted();
            }

            Value resultJsonVal = ctx.eval("js", "JSON.stringify({ env: __env, headers: __headers, logs: __logs, tests: __tests })");
            Map<String, Object> result = objectMapper.readValue(
                    resultJsonVal.asString(),
                    new TypeReference<>() {}
            );

            if (result.get("env") instanceof Map<?, ?> envMap) {
                workingVars.clear();
                envMap.forEach((k, v) -> workingVars.put(String.valueOf(k), v));
            }
            if (result.get("headers") instanceof Map<?, ?> hdrMap) {
                workingHeaders.clear();
                hdrMap.forEach((k, v) -> {
                    if (v != null) workingHeaders.put(String.valueOf(k), String.valueOf(v));
                });
            }
            if (result.get("logs") instanceof List<?> logList) {
                logList.forEach(item -> logs.add(String.valueOf(item)));
            }
            if (result.get("tests") instanceof List<?> testList) {
                for (Object item : testList) {
                    if (item instanceof Map<?, ?> tm) {
                        assertions.add(ScriptAssertionResult.builder()
                                .name(String.valueOf(tm.get("name")))
                                .passed(Boolean.TRUE.equals(tm.get("passed")))
                                .error(tm.get("error") != null ? String.valueOf(tm.get("error")) : null)
                                .build());
                    }
                }
            }
            } finally {
                timeoutTask.cancel(false);
            }
        } catch (PolyglotException ex) {
            if (ex.isCancelled()) {
                logs.add("Script execution timed out after " + maxExecutionTimeMs + " ms");
            } else {
                logs.add("Script engine error: " + ex.getMessage());
            }
        } catch (Exception ex) {
            logs.add("Script engine error: " + ex.getMessage());
        }

        return ScriptExecutionResult.builder()
                .updatedVariables(workingVars)
                .updatedHeaders(workingHeaders)
                .logs(logs)
                .assertions(assertions)
                .build();
    }

    /**
     * Validates JavaScript syntax inside a locked-down GraalJS sandbox without executing side effects.
     */
    public String validateJavaScriptSyntax(String content) {
        if (content == null || content.isBlank()) {
            return "Script content must not be empty";
        }
        try (Context ctx = Context.newBuilder("js")
                .allowHostAccess(HostAccess.NONE)
                .allowIO(false)
                .allowCreateThread(false)
                .option("engine.WarnInterpreterOnly", "false")
                .build()) {
            ctx.parse("js", content);
            return null;
        } catch (PolyglotException ex) {
            return ex.getMessage() != null ? ex.getMessage() : "Invalid JavaScript syntax";
        } catch (Exception ex) {
            return ex.getMessage() != null ? ex.getMessage() : "Script validation error";
        }
    }
}
