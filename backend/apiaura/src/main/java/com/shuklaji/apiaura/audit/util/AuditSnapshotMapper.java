package com.shuklaji.apiaura.audit.util;

import com.shuklaji.apiaura.api.entity.ApiEndpoint;
import com.shuklaji.apiaura.environment.entity.Environment;
import com.shuklaji.apiaura.folder.entity.Folder;
import com.shuklaji.apiaura.project.entity.Project;
import com.shuklaji.apiaura.project.entity.ProjectMember;
import com.shuklaji.apiaura.script.entity.Script;
import com.shuklaji.apiaura.testcase.entity.TestCase;
import com.shuklaji.apiaura.workflow.entity.Workflow;
import com.shuklaji.apiaura.workflow.entity.WorkflowMonitor;
import com.shuklaji.apiaura.workflow.entity.WorkflowStep;

import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.List;
import java.util.Map;

/**
 * Builds deterministic, flat/JSON-safe snapshots of workspace entities for audit diffing.
 */
public final class AuditSnapshotMapper {

    private AuditSnapshotMapper() {
    }

    public static Map<String, Object> fromProject(Project p) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("name", p.getName());
        m.put("description", p.getDescription());
        m.put("baseUrl", p.getBaseUrl());
        m.put("organizationId", p.getOrganization() != null ? p.getOrganization().getId().toString() : null);
        return m;
    }

    public static Map<String, Object> fromProjectMember(ProjectMember pm) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("userId", pm.getUser().getId().toString());
        m.put("userName", pm.getUser().getName());
        m.put("userEmail", pm.getUser().getEmail());
        m.put("role", pm.getRole().name());
        return m;
    }

    public static Map<String, Object> fromEnvironment(Environment e) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("name", e.getName());
        m.put("description", e.getDescription());
        m.put("isDefault", e.isDefault());
        m.put("variables", e.getVariables() != null ? new LinkedHashMap<>(e.getVariables()) : Map.of());
        m.put("disabledVariables", e.getDisabledVariables() != null ? List.copyOf(e.getDisabledVariables()) : List.of());
        return m;
    }

    public static Map<String, Object> fromFolder(Folder f) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("name", f.getName());
        m.put("description", f.getDescription());
        m.put("parentFolderId", f.getParentFolder() != null ? f.getParentFolder().getId().toString() : null);
        m.put("sortOrder", f.getSortOrder());
        return m;
    }

    public static Map<String, Object> fromApi(ApiEndpoint a) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("name", a.getName());
        m.put("description", a.getDescription());
        m.put("folderId", a.getFolder().getId().toString());
        m.put("method", a.getMethod().name());
        m.put("url", a.getUrl());
        m.put("headers", a.getHeaders());
        m.put("queryParams", a.getQueryParams());
        m.put("body", a.getBody());
        m.put("authConfig", a.getAuthConfig());
        m.put("sortOrder", a.getSortOrder());
        return m;
    }

    public static Map<String, Object> fromTestCase(TestCase tc) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("apiId", tc.getApi().getId().toString());
        m.put("name", tc.getName());
        m.put("description", tc.getDescription());
        m.put("expectedStatus", tc.getExpectedStatus());
        m.put("assertions", tc.getAssertions());
        m.put("inputOverrides", tc.getInputOverrides());
        m.put("enabled", tc.isEnabled());
        return m;
    }

    public static Map<String, Object> fromScript(Script s) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("type", s.getType().name());
        m.put("language", s.getLanguage());
        m.put("content", s.getContent());
        m.put("enabled", s.isEnabled());
        return m;
    }

    public static Map<String, Object> fromWorkflow(Workflow w) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("name", w.getName());
        m.put("description", w.getDescription());
        m.put("environmentId", w.getEnvironment() != null ? w.getEnvironment().getId().toString() : null);
        m.put("stopOnFailure", w.isStopOnFailure());
        List<Map<String, Object>> stepList = w.getSteps().stream()
                .sorted(Comparator.comparingInt(WorkflowStep::getStepOrder))
                .map(s -> {
                    Map<String, Object> sm = new LinkedHashMap<>();
                    sm.put("stepOrder", s.getStepOrder());
                    sm.put("apiId", s.getApi().getId().toString());
                    sm.put("apiName", s.getApi().getName());
                    sm.put("enabled", s.isEnabled());
                    sm.put("delayMs", s.getDelayMs());
                    sm.put("expectedStatus", s.getExpectedStatus());
                    sm.put("continueOnError", s.isContinueOnError());
                    return sm;
                })
                .toList();
        m.put("steps", stepList);
        return m;
    }

    public static Map<String, Object> fromMonitor(WorkflowMonitor mon) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("name", mon.getName());
        m.put("workflowId", mon.getWorkflow().getId().toString());
        m.put("cronExpression", mon.getCronExpression());
        m.put("enabled", mon.isEnabled());
        m.put("alertEmail", mon.getAlertEmail());
        return m;
    }
}
