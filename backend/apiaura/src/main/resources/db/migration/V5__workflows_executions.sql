-- V5: Request execution history, workflows, steps, variables, and workflow runs

CREATE TABLE request_executions (
    id uuid NOT NULL PRIMARY KEY,
    created_at timestamp(6) with time zone NOT NULL,
    updated_at timestamp(6) with time zone NOT NULL,
    request_id uuid NOT NULL,
    environment_id uuid,
    user_id uuid NOT NULL,
    status varchar(30) NOT NULL,
    method varchar(10) NOT NULL,
    resolved_url text NOT NULL,
    request_headers text,
    request_body text,
    response_status integer,
    response_headers text,
    response_body text,
    duration_ms bigint,
    response_size_bytes bigint,
    error_message text,
    executed_at timestamp(6) with time zone,
    CONSTRAINT fk_execution_request FOREIGN KEY (request_id) REFERENCES api_requests(id),
    CONSTRAINT fk_execution_environment FOREIGN KEY (environment_id) REFERENCES environments(id),
    CONSTRAINT fk_execution_user FOREIGN KEY (user_id) REFERENCES users(id),
    CONSTRAINT chk_request_executions_status CHECK (status IN ('SUCCESS', 'CLIENT_ERROR', 'SERVER_ERROR', 'NETWORK_ERROR', 'TIMEOUT', 'FAILED'))
);

CREATE INDEX idx_execution_request ON request_executions (request_id);
CREATE INDEX idx_execution_environment ON request_executions (environment_id);
CREATE INDEX idx_execution_user ON request_executions (user_id);
CREATE INDEX idx_execution_created_at ON request_executions (created_at);

CREATE TABLE workflows (
    id uuid NOT NULL PRIMARY KEY,
    created_at timestamp(6) with time zone NOT NULL,
    updated_at timestamp(6) with time zone NOT NULL,
    workspace_id uuid NOT NULL REFERENCES workspaces(id),
    created_by uuid NOT NULL REFERENCES users(id),
    name varchar(150) NOT NULL,
    description text,
    status varchar(20) NOT NULL,
    CONSTRAINT chk_workflows_status CHECK (status IN ('ACTIVE', 'INACTIVE', 'ARCHIVED'))
);

CREATE INDEX idx_workflow_workspace ON workflows (workspace_id);
CREATE INDEX idx_workflow_created_by ON workflows (created_by);

CREATE TABLE workflow_steps (
    id uuid NOT NULL PRIMARY KEY,
    created_at timestamp(6) with time zone NOT NULL,
    updated_at timestamp(6) with time zone NOT NULL,
    workflow_id uuid NOT NULL REFERENCES workflows(id),
    request_id uuid NOT NULL REFERENCES api_requests(id),
    name varchar(150) NOT NULL,
    sort_order integer NOT NULL,
    enabled boolean NOT NULL,
    continue_on_failure boolean NOT NULL,
    extract_path varchar(500),
    extract_variable varchar(150)
);

CREATE INDEX idx_workflow_step_workflow ON workflow_steps (workflow_id);
CREATE INDEX idx_workflow_step_request ON workflow_steps (request_id);

CREATE TABLE workflow_variables (
    id uuid NOT NULL PRIMARY KEY,
    created_at timestamp(6) with time zone NOT NULL,
    updated_at timestamp(6) with time zone NOT NULL,
    workflow_id uuid NOT NULL REFERENCES workflows(id),
    variable_key varchar(150) NOT NULL,
    variable_value text,
    secret boolean NOT NULL,
    enabled boolean NOT NULL,
    CONSTRAINT uk_workflow_variable UNIQUE (workflow_id, variable_key)
);

CREATE INDEX idx_workflow_variable_workflow ON workflow_variables (workflow_id);

CREATE TABLE workflow_executions (
    id uuid NOT NULL PRIMARY KEY,
    created_at timestamp(6) with time zone NOT NULL,
    updated_at timestamp(6) with time zone NOT NULL,
    workflow_id uuid NOT NULL REFERENCES workflows(id),
    environment_id uuid REFERENCES environments(id),
    executed_by uuid NOT NULL REFERENCES users(id),
    status varchar(20) NOT NULL,
    total_steps integer NOT NULL,
    completed_steps integer NOT NULL,
    failed_steps integer NOT NULL,
    duration_ms bigint NOT NULL,
    error_message text,
    CONSTRAINT chk_workflow_executions_status CHECK (status IN ('RUNNING', 'SUCCESS', 'FAILED', 'CANCELLED'))
);

CREATE INDEX idx_workflow_execution_workflow ON workflow_executions (workflow_id);
CREATE INDEX idx_workflow_execution_user ON workflow_executions (executed_by);
CREATE INDEX idx_workflow_execution_created ON workflow_executions (created_at);

CREATE TABLE workflow_step_executions (
    id uuid NOT NULL PRIMARY KEY,
    created_at timestamp(6) with time zone NOT NULL,
    updated_at timestamp(6) with time zone NOT NULL,
    workflow_execution_id uuid NOT NULL REFERENCES workflow_executions(id),
    workflow_step_id uuid NOT NULL REFERENCES workflow_steps(id),
    request_execution_id uuid REFERENCES request_executions(id),
    sort_order integer NOT NULL,
    status varchar(20) NOT NULL,
    extracted_value text,
    extracted_variable varchar(150),
    error_message text,
    duration_ms bigint NOT NULL,
    CONSTRAINT chk_workflow_step_executions_status CHECK (status IN ('RUNNING', 'SUCCESS', 'FAILED', 'CANCELLED'))
);

CREATE INDEX idx_workflow_step_execution_workflow ON workflow_step_executions (workflow_execution_id);
CREATE INDEX idx_workflow_step_execution_request ON workflow_step_executions (request_execution_id);
