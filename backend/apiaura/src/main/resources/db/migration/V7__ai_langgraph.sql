-- V7: AI assistant sessions, messages, risk-tiered actions, and LangGraph4j PostgreSQL checkpoint tables

CREATE TABLE ai_chat_sessions (
    id uuid NOT NULL PRIMARY KEY,
    created_at timestamp(6) with time zone NOT NULL,
    updated_at timestamp(6) with time zone NOT NULL,
    project_id uuid NOT NULL REFERENCES projects(id) ON DELETE CASCADE,
    user_id uuid NOT NULL REFERENCES users(id) ON DELETE CASCADE,
    environment_id uuid REFERENCES environments(id) ON DELETE SET NULL,
    thread_id varchar(120) NOT NULL,
    title varchar(200) NOT NULL,
    status varchar(30) NOT NULL DEFAULT 'ACTIVE',
    CONSTRAINT uk_ai_chat_sessions_thread_id UNIQUE (thread_id),
    CONSTRAINT chk_ai_chat_sessions_status CHECK (status IN ('ACTIVE', 'PAUSED_FOR_APPROVAL', 'ARCHIVED'))
);

CREATE INDEX idx_ai_chat_sessions_project_user_updated
    ON ai_chat_sessions (project_id, user_id, updated_at DESC);
CREATE INDEX idx_ai_chat_sessions_user_updated
    ON ai_chat_sessions (user_id, updated_at DESC);

CREATE TABLE ai_messages (
    id uuid NOT NULL PRIMARY KEY,
    created_at timestamp(6) with time zone NOT NULL,
    updated_at timestamp(6) with time zone NOT NULL,
    session_id uuid NOT NULL REFERENCES ai_chat_sessions(id) ON DELETE CASCADE,
    role varchar(20) NOT NULL,
    content text NOT NULL,
    model varchar(100),
    token_count integer,
    tool_calls jsonb,
    trace_id varchar(64),
    CONSTRAINT chk_ai_messages_role CHECK (role IN ('USER', 'ASSISTANT', 'SYSTEM', 'TOOL'))
);

CREATE INDEX idx_ai_messages_session_created
    ON ai_messages (session_id, created_at ASC);

CREATE TABLE ai_actions (
    id uuid NOT NULL PRIMARY KEY,
    created_at timestamp(6) with time zone NOT NULL,
    updated_at timestamp(6) with time zone NOT NULL,
    session_id uuid NOT NULL REFERENCES ai_chat_sessions(id) ON DELETE CASCADE,
    message_id uuid REFERENCES ai_messages(id) ON DELETE SET NULL,
    project_id uuid NOT NULL REFERENCES projects(id) ON DELETE CASCADE,
    user_id uuid NOT NULL REFERENCES users(id) ON DELETE CASCADE,
    tool_name varchar(100) NOT NULL,
    tool_call_id varchar(120),
    resource_type varchar(50),
    resource_id uuid,
    action_payload jsonb NOT NULL DEFAULT '{}'::jsonb,
    risk_level varchar(20) NOT NULL,
    status varchar(30) NOT NULL,
    confirmation_required boolean NOT NULL DEFAULT false,
    confirmed boolean,
    confirmed_by uuid REFERENCES users(id) ON DELETE SET NULL,
    confirmed_at timestamp(6) with time zone,
    checkpoint_id varchar(120),
    result jsonb,
    error_message text,
    executed_at timestamp(6) with time zone,
    CONSTRAINT chk_ai_actions_risk CHECK (risk_level IN ('LOW', 'MEDIUM', 'HIGH', 'CRITICAL')),
    CONSTRAINT chk_ai_actions_status CHECK (status IN ('PENDING', 'CONFIRMED', 'REJECTED', 'RUNNING', 'SUCCESS', 'FAILED'))
);

CREATE INDEX idx_ai_actions_session_created
    ON ai_actions (session_id, created_at DESC);
CREATE INDEX idx_ai_actions_project_status
    ON ai_actions (project_id, status);

-- LangGraph4j PostgresSaver v1.1 checkpoint persistence tables
CREATE TABLE IF NOT EXISTS LG4JThread (
    thread_id uuid PRIMARY KEY,
    thread_name varchar(255),
    is_released boolean DEFAULT false NOT NULL
);

CREATE TABLE IF NOT EXISTS LG4JCheckpoint (
    checkpoint_id uuid PRIMARY KEY,
    parent_checkpoint_id uuid,
    thread_id uuid NOT NULL,
    node_id varchar(255),
    next_node_id varchar(255),
    state_data text NOT NULL,
    state_content_type varchar(100) NOT NULL,
    saved_at timestamp with time zone DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT fk_lg4j_thread
        FOREIGN KEY (thread_id)
        REFERENCES LG4JThread(thread_id)
        ON DELETE CASCADE
);

CREATE INDEX IF NOT EXISTS idx_lg4jcheckpoint_thread_id
    ON LG4JCheckpoint (thread_id);
CREATE INDEX IF NOT EXISTS idx_lg4jcheckpoint_thread_id_saved_at_desc
    ON LG4JCheckpoint (thread_id, saved_at DESC);
CREATE UNIQUE INDEX IF NOT EXISTS idx_unique_lg4jthread_thread_name_unreleased
    ON LG4JThread (thread_name) WHERE is_released = false;
