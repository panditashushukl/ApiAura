package com.shuklaji.apiaura.ai.policy;

import com.shuklaji.apiaura.ai.enums.AiActionRisk;
import com.shuklaji.apiaura.common.exception.ForbiddenException;
import com.shuklaji.apiaura.project.entity.Project;
import com.shuklaji.apiaura.project.service.ProjectAccessHelper;
import org.junit.jupiter.api.Test;

import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class AiRiskClassifierAndPermissionTest {

    private final AiRiskClassifier classifier = new AiRiskClassifier();

    @Test
    void classifiesToolsIntoExpectedRiskTiers() {
        assertEquals(AiActionRisk.LOW, classifier.classify("list_project_apis"));
        assertEquals(AiActionRisk.LOW, classifier.classify("list_environments"));
        assertFalse(classifier.requiresConfirmation(AiActionRisk.LOW));

        assertEquals(AiActionRisk.MEDIUM, classifier.classify("create_api_endpoint"));
        assertTrue(classifier.requiresConfirmation(AiActionRisk.MEDIUM));

        assertEquals(AiActionRisk.HIGH, classifier.classify("execute_saved_api"));
        assertTrue(classifier.requiresConfirmation(AiActionRisk.HIGH));

        assertEquals(AiActionRisk.CRITICAL, classifier.classify("delete_everything_unknown"));
        assertTrue(classifier.requiresConfirmation(AiActionRisk.CRITICAL));
    }

    @Test
    void enforcesEditorCheckForMutatingToolsAndRejectsUnknownTools() {
        ProjectAccessHelper accessHelper = mock(ProjectAccessHelper.class);
        AiPermissionService permissionService = new AiPermissionService(accessHelper, classifier);
        UUID projectId = UUID.randomUUID();
        UUID userId = UUID.randomUUID();

        when(accessHelper.requireMember(projectId, userId)).thenReturn(new Project());
        when(accessHelper.requireEditor(projectId, userId)).thenThrow(new ForbiddenException("Viewers cannot modify"));

        assertTrue(permissionService.canExecuteTool(projectId, userId, "list_project_apis"));
        verify(accessHelper).requireMember(projectId, userId);

        assertFalse(permissionService.canExecuteTool(projectId, userId, "create_api_endpoint"));
        assertThrows(ForbiddenException.class,
                () -> permissionService.assertCanExecuteTool(projectId, userId, "create_api_endpoint"));

        assertFalse(permissionService.canExecuteTool(projectId, userId, "unknown_tool"));
    }
}
