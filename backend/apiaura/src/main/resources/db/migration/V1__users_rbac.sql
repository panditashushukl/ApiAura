-- V1: Core users, RBAC roles/permissions, auth configs, and tokens

CREATE TABLE users (
    id uuid NOT NULL PRIMARY KEY,
    created_at timestamp(6) with time zone NOT NULL,
    updated_at timestamp(6) with time zone NOT NULL,
    name varchar(100) NOT NULL,
    email varchar(255) NOT NULL,
    password_hash varchar(255) NOT NULL,
    status varchar(30) NOT NULL,
    last_login_at timestamp(6) with time zone,
    mobile_number varchar(30),
    organization_id uuid,
    CONSTRAINT uk_users_email UNIQUE (email),
    CONSTRAINT chk_users_status CHECK (status IN ('ACTIVE', 'INACTIVE', 'SUSPENDED', 'PENDING'))
);

CREATE INDEX idx_users_email ON users (email);

CREATE TABLE roles (
    id uuid NOT NULL PRIMARY KEY,
    created_at timestamp(6) with time zone NOT NULL,
    updated_at timestamp(6) with time zone NOT NULL,
    name varchar(100) NOT NULL,
    code varchar(100) NOT NULL,
    description varchar(500),
    system_role boolean NOT NULL,
    organization_id uuid,
    CONSTRAINT uk_role_code UNIQUE (code)
);

CREATE TABLE permissions (
    id uuid NOT NULL PRIMARY KEY,
    created_at timestamp(6) with time zone NOT NULL,
    updated_at timestamp(6) with time zone NOT NULL,
    name varchar(150) NOT NULL,
    code varchar(150) NOT NULL,
    resource varchar(100),
    action varchar(100),
    description varchar(500),
    CONSTRAINT uk_permission_code UNIQUE (code)
);

CREATE TABLE user_roles (
    id uuid NOT NULL PRIMARY KEY,
    created_at timestamp(6) with time zone NOT NULL,
    updated_at timestamp(6) with time zone NOT NULL,
    user_id uuid NOT NULL REFERENCES users(id),
    role_id uuid NOT NULL REFERENCES roles(id),
    assigned_at timestamp(6) with time zone NOT NULL,
    CONSTRAINT uk_user_role UNIQUE (user_id, role_id)
);

CREATE TABLE role_permissions (
    id uuid NOT NULL PRIMARY KEY,
    created_at timestamp(6) with time zone NOT NULL,
    updated_at timestamp(6) with time zone NOT NULL,
    role_id uuid NOT NULL REFERENCES roles(id),
    permission_id uuid NOT NULL REFERENCES permissions(id),
    assigned_at timestamp(6) with time zone NOT NULL,
    CONSTRAINT uk_role_permission UNIQUE (role_id, permission_id)
);

CREATE TABLE auth_configs (
    id uuid NOT NULL PRIMARY KEY,
    created_at timestamp(6) with time zone NOT NULL,
    updated_at timestamp(6) with time zone NOT NULL,
    name varchar(150) NOT NULL,
    auth_type varchar(30) NOT NULL,
    config_json text,
    created_by uuid NOT NULL REFERENCES users(id),
    CONSTRAINT chk_auth_configs_type CHECK (auth_type IN ('NONE', 'BASIC', 'BEARER', 'API_KEY', 'OAUTH2'))
);

CREATE INDEX idx_auth_config_created_by ON auth_configs (created_by);

CREATE TABLE refresh_tokens (
    id uuid NOT NULL PRIMARY KEY,
    created_at timestamp(6) with time zone NOT NULL,
    updated_at timestamp(6) with time zone NOT NULL,
    user_id uuid NOT NULL REFERENCES users(id),
    token_hash varchar(255) NOT NULL,
    expires_at timestamp(6) with time zone NOT NULL,
    revoked_at timestamp(6) with time zone,
    CONSTRAINT uk_refresh_tokens_token_hash UNIQUE (token_hash)
);

CREATE INDEX idx_refresh_token_user ON refresh_tokens (user_id);
CREATE INDEX idx_refresh_token_hash ON refresh_tokens (token_hash);

CREATE TABLE password_reset_tokens (
    id uuid NOT NULL PRIMARY KEY,
    user_id uuid NOT NULL REFERENCES users(id),
    token_hash varchar(128) NOT NULL,
    expires_at timestamp(6) with time zone NOT NULL,
    used_at timestamp(6) with time zone,
    created_at timestamp(6) with time zone NOT NULL,
    CONSTRAINT uk_password_reset_tokens_token_hash UNIQUE (token_hash)
);
