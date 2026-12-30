-- V9: Enterprise keyset/cursor indexes, dual-provider LLM usage telemetry, and async background jobs

-- 1. High-volume keyset pagination composite indexes (created_at DESC, id DESC)
CREATE INDEX IF NOT EXISTS idx_execution_logs_project_keyset
    ON execution_logs (project_id, created_at DESC, id DESC);
CREATE INDEX IF NOT EXISTS idx_execution_logs_user_keyset
    ON execution_logs (user_id, created_at DESC, id DESC);
CREATE INDEX IF NOT EXISTS idx_execution_logs_project_method_success
    ON execution_logs (project_id, method, success, created_at DESC);

CREATE INDEX IF NOT EXISTS idx_audit_logs_project_keyset
    ON activity_audit_logs (project_id, created_at DESC, id DESC);
CREATE INDEX IF NOT EXISTS idx_audit_logs_project_action_entity
    ON activity_audit_logs (project_id, action, entity_type, created_at DESC);

CREATE INDEX IF NOT EXISTS idx_users_status_created_keyset
    ON users (status, created_at DESC, id DESC);
CREATE INDEX IF NOT EXISTS idx_organizations_status_created_keyset
    ON organizations (status, created_at DESC, id DESC);
CREATE INDEX IF NOT EXISTS idx_roles_org_system_created
    ON roles (organization_id, system_role, created_at DESC);
CREATE INDEX IF NOT EXISTS idx_permissions_resource_action
    ON permissions (resource, action);

-- 2. Dual-provider LLM usage & telemetry events (Groq + Google Gemini free-tier-first)
CREATE TABLE IF NOT EXISTS ai_usage_events (
    id uuid NOT NULL PRIMARY KEY,
    created_at timestamp(6) with time zone NOT NULL,
    updated_at timestamp(6) with time zone NOT NULL,
    organization_id uuid,
    project_id uuid,
    user_id uuid,
    session_id uuid,
    provider varchar(30) NOT NULL,
    model_id varchar(120) NOT NULL,
    task_capability varchar(50) NOT NULL,
    agent_node varchar(80),
    prompt_tokens integer NOT NULL DEFAULT 0,
    completion_tokens integer NOT NULL DEFAULT 0,
    total_tokens integer NOT NULL DEFAULT 0,
    latency_ms bigint NOT NULL DEFAULT 0,
    success boolean NOT NULL DEFAULT false,
    fallback_used boolean NOT NULL DEFAULT false,
    rate_limited boolean NOT NULL DEFAULT false,
    free_tier boolean NOT NULL DEFAULT true,
    cache_hit boolean NOT NULL DEFAULT false,
    error_category varchar(40),
    error_message varchar(500),
    routing_reason varchar(250),
    trace_id varchar(64)
);

CREATE INDEX IF NOT EXISTS idx_ai_usage_events_created_keyset
    ON ai_usage_events (created_at DESC, id DESC);
CREATE INDEX IF NOT EXISTS idx_ai_usage_events_provider_model_created
    ON ai_usage_events (provider, model_id, created_at DESC);
CREATE INDEX IF NOT EXISTS idx_ai_usage_events_project_created
    ON ai_usage_events (project_id, created_at DESC);
CREATE INDEX IF NOT EXISTS idx_ai_usage_events_success_fallback
    ON ai_usage_events (success, fallback_used, rate_limited, created_at DESC);

-- 3. Asynchronous background jobs (HTTP 202 Accepted bulk exports / long-running tasks)
CREATE TABLE IF NOT EXISTS async_jobs (
    id uuid NOT NULL PRIMARY KEY,
    created_at timestamp(6) with time zone NOT NULL,
    updated_at timestamp(6) with time zone NOT NULL,
    organization_id uuid,
    project_id uuid,
    user_id uuid NOT NULL REFERENCES users(id) ON DELETE CASCADE,
    job_type varchar(60) NOT NULL,
    status varchar(30) NOT NULL DEFAULT 'PENDING',
    progress integer NOT NULL DEFAULT 0,
    idempotency_key varchar(120),
    content_type varchar(100),
    file_name varchar(200),
    result_meta jsonb,
    result_content text,
    error_message varchar(1000),
    attempt_count integer NOT NULL DEFAULT 0,
    started_at timestamp(6) with time zone,
    completed_at timestamp(6) with time zone,
    CONSTRAINT chk_async_jobs_status CHECK (status IN ('PENDING', 'RUNNING', 'COMPLETED', 'FAILED', 'CANCELLED')),
    CONSTRAINT chk_async_jobs_progress CHECK (progress >= 0 AND progress <= 100)
);

CREATE UNIQUE INDEX IF NOT EXISTS uk_async_jobs_user_idempotency
    ON async_jobs (user_id, idempotency_key)
    WHERE idempotency_key IS NOT NULL;
CREATE INDEX IF NOT EXISTS idx_async_jobs_user_created
    ON async_jobs (user_id, created_at DESC, id DESC);
CREATE INDEX IF NOT EXISTS idx_async_jobs_project_status
    ON async_jobs (project_id, status, created_at DESC);
