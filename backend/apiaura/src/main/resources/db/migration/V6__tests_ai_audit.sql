-- V6: Automated tests, AI assistant sessions/actions, and audit logs

CREATE TABLE test_suites (
    id uuid NOT NULL PRIMARY KEY,
    created_at timestamp(6) with time zone NOT NULL,
    updated_at timestamp(6) with time zone NOT NULL,
    collection_id uuid NOT NULL REFERENCES collections(id),
    name varchar(150) NOT NULL,
    description text,
    enabled boolean NOT NULL
);

CREATE INDEX idx_test_suite_collection ON test_suites (collection_id);

CREATE TABLE api_tests (
    id uuid NOT NULL PRIMARY KEY,
    created_at timestamp(6) with time zone NOT NULL,
    updated_at timestamp(6) with time zone NOT NULL,
    test_suite_id uuid NOT NULL REFERENCES test_suites(id),
    request_id uuid NOT NULL REFERENCES api_requests(id),
    name varchar(150) NOT NULL,
    description text,
    enabled boolean NOT NULL,
    sort_order integer NOT NULL
);

CREATE INDEX idx_api_test_suite ON api_tests (test_suite_id);
CREATE INDEX idx_api_test_request ON api_tests (request_id);

CREATE TABLE test_assertions (
    id uuid NOT NULL PRIMARY KEY,
    created_at timestamp(6) with time zone NOT NULL,
    updated_at timestamp(6) with time zone NOT NULL,
    api_test_id uuid NOT NULL REFERENCES api_tests(id),
    assertion_type varchar(50) NOT NULL,
    target varchar(500),
    expected_value text,
    enabled boolean NOT NULL,
    sort_order integer NOT NULL,
    CONSTRAINT chk_test_assertions_type CHECK (assertion_type IN (
        'STATUS_CODE_EQUALS',
        'RESPONSE_TIME_LESS_THAN',
        'BODY_CONTAINS',
        'BODY_NOT_CONTAINS',
        'HEADER_EXISTS',
        'HEADER_EQUALS',
        'JSON_PATH_EXISTS',
        'JSON_PATH_EQUALS',
        'JSON_PATH_CONTAINS'
    ))
);

CREATE INDEX idx_test_assertion_test ON test_assertions (api_test_id);

CREATE TABLE test_executions (
    id uuid NOT NULL PRIMARY KEY,
    created_at timestamp(6) with time zone NOT NULL,
    updated_at timestamp(6) with time zone NOT NULL,
    test_suite_id uuid NOT NULL REFERENCES test_suites(id),
    request_execution_id uuid REFERENCES request_executions(id),
    environment_id uuid REFERENCES environments(id),
    executed_by uuid NOT NULL REFERENCES users(id),
    status varchar(20) NOT NULL,
    total_tests integer NOT NULL,
    passed_tests integer NOT NULL,
    failed_tests integer NOT NULL,
    duration_ms bigint NOT NULL,
    CONSTRAINT chk_test_executions_status CHECK (status IN ('PASSED', 'FAILED', 'ERROR'))
);

CREATE INDEX idx_test_execution_suite ON test_executions (test_suite_id);
CREATE INDEX idx_test_execution_request ON test_executions (request_execution_id);
CREATE INDEX idx_test_execution_user ON test_executions (executed_by);

CREATE TABLE test_results (
    id uuid NOT NULL PRIMARY KEY,
    created_at timestamp(6) with time zone NOT NULL,
    updated_at timestamp(6) with time zone NOT NULL,
    test_execution_id uuid NOT NULL REFERENCES test_executions(id),
    assertion_id uuid NOT NULL REFERENCES test_assertions(id),
    status varchar(20) NOT NULL,
    actual_value text,
    expected_value text,
    message text,
    duration_ms bigint NOT NULL,
    CONSTRAINT chk_test_results_status CHECK (status IN ('PASSED', 'FAILED', 'ERROR'))
);

CREATE INDEX idx_test_result_execution ON test_results (test_execution_id);
CREATE INDEX idx_test_result_assertion ON test_results (assertion_id);

CREATE TABLE ai_chat_sessions (
    id uuid NOT NULL PRIMARY KEY,
    created_at timestamp(6) with time zone NOT NULL,
    updated_at timestamp(6) with time zone NOT NULL,
    workspace_id uuid NOT NULL REFERENCES workspaces(id),
    user_id uuid NOT NULL REFERENCES users(id),
    title varchar(200) NOT NULL
);

CREATE INDEX idx_ai_session_workspace ON ai_chat_sessions (workspace_id);
CREATE INDEX idx_ai_session_user ON ai_chat_sessions (user_id);

CREATE TABLE ai_messages (
    id uuid NOT NULL PRIMARY KEY,
    created_at timestamp(6) with time zone NOT NULL,
    updated_at timestamp(6) with time zone NOT NULL,
    session_id uuid NOT NULL REFERENCES ai_chat_sessions(id),
    role varchar(20) NOT NULL,
    content text NOT NULL,
    CONSTRAINT chk_ai_messages_role CHECK (role IN ('USER', 'ASSISTANT', 'SYSTEM', 'TOOL'))
);

CREATE INDEX idx_ai_message_session ON ai_messages (session_id);

CREATE TABLE ai_actions (
    id uuid NOT NULL PRIMARY KEY,
    created_at timestamp(6) with time zone NOT NULL,
    updated_at timestamp(6) with time zone NOT NULL,
    session_id uuid NOT NULL REFERENCES ai_chat_sessions(id),
    message_id uuid REFERENCES ai_messages(id),
    tool_name varchar(100) NOT NULL,
    risk varchar(20) NOT NULL,
    status varchar(20) NOT NULL,
    input_json text,
    output_json text,
    error_message text,
    confirmation_required boolean NOT NULL,
    confirmed boolean NOT NULL,
    CONSTRAINT chk_ai_actions_risk CHECK (risk IN ('LOW', 'MEDIUM', 'HIGH', 'CRITICAL')),
    CONSTRAINT chk_ai_actions_status CHECK (status IN ('PENDING', 'CONFIRMED', 'RUNNING', 'SUCCESS', 'FAILED', 'REJECTED'))
);

CREATE INDEX idx_ai_action_session ON ai_actions (session_id);
CREATE INDEX idx_ai_action_message ON ai_actions (message_id);
CREATE INDEX idx_ai_action_status ON ai_actions (status);

CREATE TABLE audit_logs (
    id uuid NOT NULL PRIMARY KEY,
    created_at timestamp(6) with time zone NOT NULL,
    updated_at timestamp(6) with time zone NOT NULL,
    user_id uuid REFERENCES users(id),
    workspace_id uuid REFERENCES workspaces(id),
    action varchar(100) NOT NULL,
    resource_type varchar(100),
    resource_id uuid,
    ip_address varchar(100),
    user_agent text,
    metadata text
);

CREATE INDEX idx_audit_user ON audit_logs (user_id);
CREATE INDEX idx_audit_workspace ON audit_logs (workspace_id);
CREATE INDEX idx_audit_action ON audit_logs (action);
CREATE INDEX idx_audit_created_at ON audit_logs (created_at);
