-- V5: Execution history logs and scheduled workflow monitors

CREATE TABLE execution_logs (
    id uuid NOT NULL PRIMARY KEY,
    created_at timestamp(6) with time zone NOT NULL,
    updated_at timestamp(6) with time zone NOT NULL,
    user_id uuid REFERENCES users(id) ON DELETE SET NULL,
    project_id uuid REFERENCES projects(id) ON DELETE CASCADE,
    api_id uuid REFERENCES apis(id) ON DELETE SET NULL,
    workflow_id uuid REFERENCES workflows(id) ON DELETE SET NULL,
    method varchar(16) NOT NULL,
    resolved_url varchar(2000) NOT NULL,
    status_code integer,
    success boolean NOT NULL DEFAULT false,
    duration_ms bigint NOT NULL DEFAULT 0,
    size_bytes bigint NOT NULL DEFAULT 0,
    response_body text,
    error text
);

CREATE INDEX idx_execution_logs_user_id ON execution_logs (user_id);
CREATE INDEX idx_execution_logs_project_id ON execution_logs (project_id);
CREATE INDEX idx_execution_logs_created_at ON execution_logs (created_at DESC);

CREATE TABLE workflow_monitors (
    id uuid NOT NULL PRIMARY KEY,
    created_at timestamp(6) with time zone NOT NULL,
    updated_at timestamp(6) with time zone NOT NULL,
    workflow_id uuid NOT NULL REFERENCES workflows(id) ON DELETE CASCADE,
    name varchar(150) NOT NULL,
    cron_expression varchar(100) NOT NULL,
    enabled boolean NOT NULL DEFAULT true,
    alert_email varchar(255),
    last_run_at timestamp(6) with time zone,
    last_status varchar(30),
    last_summary varchar(500)
);

CREATE INDEX idx_workflow_monitors_workflow_id ON workflow_monitors (workflow_id);
CREATE INDEX idx_workflow_monitors_enabled ON workflow_monitors (enabled);
