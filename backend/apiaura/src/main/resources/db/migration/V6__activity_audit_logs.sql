-- V6: Time-partitioned activity & change audit logs across Project, Environment, Folder, API, TestCase, Script, Workbench, Workflow, and Monitor

CREATE TABLE activity_audit_logs (
    id uuid NOT NULL,
    created_at timestamp(6) with time zone NOT NULL,
    updated_at timestamp(6) with time zone NOT NULL,
    organization_id uuid,
    project_id uuid NOT NULL,
    entity_type varchar(40) NOT NULL,
    entity_id uuid,
    entity_name varchar(200),
    action varchar(40) NOT NULL,
    actor_id uuid,
    actor_name varchar(100),
    actor_email varchar(255),
    actor_role varchar(30) NOT NULL,
    before_state jsonb,
    after_state jsonb,
    diff jsonb,
    trace_id varchar(64),
    ip_address varchar(64),
    user_agent varchar(300),
    PRIMARY KEY (id, created_at)
) PARTITION BY RANGE (created_at);

-- Default catch-all partition so inserts never fail outside explicit monthly ranges
CREATE TABLE activity_audit_logs_default PARTITION OF activity_audit_logs DEFAULT;

CREATE INDEX idx_audit_logs_project_created ON activity_audit_logs (project_id, created_at DESC);
CREATE INDEX idx_audit_logs_entity ON activity_audit_logs (entity_type, entity_id, created_at DESC);
CREATE INDEX idx_audit_logs_actor ON activity_audit_logs (actor_id, created_at DESC);
CREATE INDEX idx_audit_logs_role ON activity_audit_logs (actor_role);
CREATE INDEX idx_audit_logs_diff_gin ON activity_audit_logs USING GIN (diff);
