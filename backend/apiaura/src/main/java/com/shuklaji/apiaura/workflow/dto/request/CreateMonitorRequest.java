package com.shuklaji.apiaura.workflow.dto.request;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.Getter;
import lombok.Setter;

import java.util.UUID;

@Getter
@Setter
public class CreateMonitorRequest {

    @NotNull(message = "Workflow ID is required")
    private UUID workflowId;

    @NotBlank(message = "Monitor name is required")
    @Size(max = 150)
    private String name;

    @NotBlank(message = "Cron expression is required")
    @Size(max = 100)
    private String cronExpression;

    private Boolean enabled = true;

    @Size(max = 255)
    private String alertEmail;
}
