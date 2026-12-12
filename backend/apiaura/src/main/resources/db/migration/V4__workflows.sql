-- V4: Custom API execution workflows and ordered workflow steps

CREATE TABLE workflows (
    id uuid NOT NULL PRIMARY KEY,
    created_at timestamp(6) with time zone NOT NULL,
    updated_at timestamp(6) with time zone NOT NULL,
    project_id uuid NOT NULL REFERENCES projects(id) ON DELETE CASCADE,
    environment_id uuid REFERENCES environments(id) ON DELETE SET NULL,
    name varchar(150) NOT NULL,
    description varchar(1000),
    stop_on_failure boolean NOT NULL DEFAULT true,
    created_by uuid REFERENCES users(id) ON DELETE SET NULL
);

CREATE INDEX idx_workflows_project_id ON workflows (project_id);
CREATE INDEX idx_workflows_environment_id ON workflows (environment_id);

CREATE TABLE workflow_steps (
    id uuid NOT NULL PRIMARY KEY,
    created_at timestamp(6) with time zone NOT NULL,
    updated_at timestamp(6) with time zone NOT NULL,
    workflow_id uuid NOT NULL REFERENCES workflows(id) ON DELETE CASCADE,
    api_id uuid NOT NULL REFERENCES apis(id) ON DELETE CASCADE,
    step_order integer NOT NULL DEFAULT 0,
    enabled boolean NOT NULL DEFAULT true,
    delay_ms integer NOT NULL DEFAULT 0,
    expected_status integer,
    extract_variables jsonb,
    header_overrides jsonb,
    query_param_overrides jsonb,
    body_override text,
    continue_on_error boolean NOT NULL DEFAULT false
);

CREATE INDEX idx_workflow_steps_workflow_id ON workflow_steps (workflow_id);
CREATE INDEX idx_workflow_steps_api_id ON workflow_steps (api_id);
