package com.shuklaji.apiaura.workflow.service;

import com.shuklaji.apiaura.audit.service.AuditEventPublisher;
import com.shuklaji.apiaura.audit.util.AuditSnapshotMapper;
import com.shuklaji.apiaura.common.enums.AuditAction;
import com.shuklaji.apiaura.common.enums.AuditEntityType;
import com.shuklaji.apiaura.common.exception.BadRequestException;
import com.shuklaji.apiaura.common.exception.ResourceNotFoundException;
import com.shuklaji.apiaura.project.service.ProjectAccessHelper;
import com.shuklaji.apiaura.workflow.dto.request.CreateMonitorRequest;
import com.shuklaji.apiaura.workflow.dto.response.WorkflowExecutionResponse;
import com.shuklaji.apiaura.workflow.dto.response.WorkflowMonitorResponse;
import com.shuklaji.apiaura.workflow.entity.Workflow;
import com.shuklaji.apiaura.workflow.entity.WorkflowMonitor;
import com.shuklaji.apiaura.workflow.repository.WorkflowMonitorRepository;
import com.shuklaji.apiaura.workflow.repository.WorkflowRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.scheduling.support.CronExpression;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.time.ZoneOffset;
import java.time.ZonedDateTime;
import java.util.List;
import java.util.UUID;

@Slf4j
@Service
@RequiredArgsConstructor
public class WorkflowMonitorService {

    private final WorkflowMonitorRepository monitorRepository;
    private final WorkflowRepository workflowRepository;
    private final ProjectAccessHelper projectAccessHelper;
    private final WorkflowService workflowService;
    private final ObjectProvider<JavaMailSender> mailSenderProvider;
    private final AuditEventPublisher auditPublisher;

    @Transactional(readOnly = true)
    public List<WorkflowMonitorResponse> getByProject(UUID projectId, UUID userId) {
        projectAccessHelper.requireMember(projectId, userId);
        return monitorRepository.findAllByWorkflowProjectIdOrderByCreatedAtDesc(projectId).stream()
                .map(this::toResponse)
                .toList();
    }

    @Transactional(readOnly = true)
    public List<WorkflowMonitorResponse> getByWorkflow(UUID workflowId, UUID userId) {
        Workflow wf = workflowRepository.findById(workflowId)
                .orElseThrow(() -> new ResourceNotFoundException("Workflow not found"));
        projectAccessHelper.requireMember(wf.getProject().getId(), userId);
        return monitorRepository.findAllByWorkflowIdOrderByCreatedAtDesc(workflowId).stream()
                .map(this::toResponse)
                .toList();
    }

    @Transactional
    public WorkflowMonitorResponse create(UUID userId, CreateMonitorRequest request) {
        Workflow wf = workflowRepository.findById(request.getWorkflowId())
                .orElseThrow(() -> new ResourceNotFoundException("Workflow not found"));
        projectAccessHelper.requireEditor(wf.getProject().getId(), userId);

        validateCron(request.getCronExpression());

        WorkflowMonitor monitor = new WorkflowMonitor();
        monitor.setWorkflow(wf);
        monitor.setName(request.getName().trim());
        monitor.setCronExpression(request.getCronExpression().trim());
        monitor.setEnabled(request.getEnabled() == null || request.getEnabled());
        monitor.setAlertEmail(request.getAlertEmail() != null && !request.getAlertEmail().isBlank()
                ? request.getAlertEmail().trim()
                : null);

        WorkflowMonitor saved = monitorRepository.save(monitor);
        auditPublisher.publishChange(
                null, wf.getProject().getId(), AuditEntityType.MONITOR, saved.getId(), saved.getName(),
                AuditAction.CREATED, userId, null, AuditSnapshotMapper.fromMonitor(saved)
        );
        return toResponse(saved);
    }

    @Transactional
    public WorkflowMonitorResponse toggle(UUID monitorId, UUID userId, boolean enabled) {
        WorkflowMonitor monitor = monitorRepository.findById(monitorId)
                .orElseThrow(() -> new ResourceNotFoundException("Monitor not found"));
        UUID projectId = monitor.getWorkflow().getProject().getId();
        projectAccessHelper.requireEditor(projectId, userId);
        var before = AuditSnapshotMapper.fromMonitor(monitor);
        monitor.setEnabled(enabled);
        WorkflowMonitor saved = monitorRepository.save(monitor);
        auditPublisher.publishChange(
                null, projectId, AuditEntityType.MONITOR, saved.getId(), saved.getName(),
                enabled ? AuditAction.ENABLED : AuditAction.DISABLED, userId, before, AuditSnapshotMapper.fromMonitor(saved)
        );
        return toResponse(saved);
    }

    @Transactional
    public void delete(UUID monitorId, UUID userId) {
        WorkflowMonitor monitor = monitorRepository.findById(monitorId)
                .orElseThrow(() -> new ResourceNotFoundException("Monitor not found"));
        UUID projectId = monitor.getWorkflow().getProject().getId();
        projectAccessHelper.requireEditor(projectId, userId);
        var before = AuditSnapshotMapper.fromMonitor(monitor);
        String name = monitor.getName();
        monitorRepository.delete(monitor);
        auditPublisher.publishChange(
                null, projectId, AuditEntityType.MONITOR, monitorId, name,
                AuditAction.DELETED, userId, before, null
        );
    }

    @Scheduled(fixedDelay = 60_000)
    @Transactional
    public void runDueMonitors() {
        ZonedDateTime now = ZonedDateTime.now(ZoneOffset.UTC);
        List<WorkflowMonitor> enabledMonitors = monitorRepository.findAllByEnabledTrue();

        for (WorkflowMonitor monitor : enabledMonitors) {
            try {
                CronExpression cron = CronExpression.parse(monitor.getCronExpression());
                ZonedDateTime baseline = monitor.getLastRunAt() != null
                        ? monitor.getLastRunAt().atZone(ZoneOffset.UTC)
                        : monitor.getCreatedAt().atZone(ZoneOffset.UTC);

                ZonedDateTime nextDue = cron.next(baseline);
                if (nextDue != null && !nextDue.isAfter(now)) {
                    UUID ownerId = monitor.getWorkflow().getCreatedBy() != null
                            ? monitor.getWorkflow().getCreatedBy().getId()
                            : null;
                    if (ownerId == null) {
                        continue;
                    }
                    WorkflowExecutionResponse exec = workflowService.execute(
                            monitor.getWorkflow().getId(),
                            ownerId,
                            null
                    );
                    monitor.setLastRunAt(Instant.now());
                    monitor.setLastStatus(exec.isSuccess() ? "PASSED" : "FAILED");
                    monitor.setLastSummary(
                            exec.getPassedSteps() + "/" + exec.getTotalSteps() + " steps passed in " + exec.getTotalDurationMs() + "ms"
                    );
                    monitorRepository.save(monitor);

                    if (!exec.isSuccess() && monitor.getAlertEmail() != null) {
                        sendAlertEmail(monitor, exec);
                    }
                }
            } catch (Exception ex) {
                log.warn("Monitor {} execution failed: {}", monitor.getId(), ex.getMessage());
            }
        }
    }

    private void sendAlertEmail(WorkflowMonitor monitor, WorkflowExecutionResponse exec) {
        JavaMailSender sender = mailSenderProvider.getIfAvailable();
        if (sender == null) return;
        try {
            SimpleMailMessage msg = new SimpleMailMessage();
            msg.setTo(monitor.getAlertEmail());
            msg.setSubject("[ApiAura Monitor Alert] " + monitor.getName() + " FAILED");
            msg.setText("Workflow '" + exec.getWorkflowName() + "' failed: "
                    + exec.getPassedSteps() + "/" + exec.getTotalSteps() + " steps passed.");
            sender.send(msg);
        } catch (Exception ex) {
            log.warn("Failed to send monitor alert email to {}: {}", monitor.getAlertEmail(), ex.getMessage());
        }
    }

    private void validateCron(String expr) {
        try {
            CronExpression.parse(expr.trim());
        } catch (IllegalArgumentException ex) {
            throw new BadRequestException("Invalid Spring cron expression (expected 6 fields, e.g. '0 */5 * * * *'): " + ex.getMessage());
        }
    }

    private WorkflowMonitorResponse toResponse(WorkflowMonitor m) {
        return WorkflowMonitorResponse.builder()
                .id(m.getId())
                .workflowId(m.getWorkflow().getId())
                .workflowName(m.getWorkflow().getName())
                .name(m.getName())
                .cronExpression(m.getCronExpression())
                .enabled(m.isEnabled())
                .alertEmail(m.getAlertEmail())
                .lastRunAt(m.getLastRunAt())
                .lastStatus(m.getLastStatus())
                .lastSummary(m.getLastSummary())
                .createdAt(m.getCreatedAt())
                .build();
    }
}
