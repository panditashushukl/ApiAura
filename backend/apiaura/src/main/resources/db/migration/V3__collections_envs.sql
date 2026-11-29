-- V3: Collections, folders, variables, collection auth, and environments

CREATE TABLE collections (
    id uuid NOT NULL PRIMARY KEY,
    created_at timestamp(6) with time zone NOT NULL,
    updated_at timestamp(6) with time zone NOT NULL,
    workspace_id uuid NOT NULL REFERENCES workspaces(id),
    name varchar(150) NOT NULL,
    description text,
    pre_request_script text,
    post_request_script text,
    documentation text,
    created_by uuid NOT NULL REFERENCES users(id)
);

CREATE INDEX idx_collection_workspace_id ON collections (workspace_id);
CREATE INDEX idx_collection_created_by ON collections (created_by);

CREATE TABLE collection_folders (
    id uuid NOT NULL PRIMARY KEY,
    created_at timestamp(6) with time zone NOT NULL,
    updated_at timestamp(6) with time zone NOT NULL,
    collection_id uuid NOT NULL REFERENCES collections(id),
    parent_folder_id uuid REFERENCES collection_folders(id),
    name varchar(150) NOT NULL,
    description text,
    pre_request_script text,
    post_request_script text,
    sort_order integer NOT NULL
);

CREATE INDEX idx_collection_folder_collection_id ON collection_folders (collection_id);
CREATE INDEX idx_collection_folder_parent_id ON collection_folders (parent_folder_id);

CREATE TABLE collection_variables (
    id uuid NOT NULL PRIMARY KEY,
    created_at timestamp(6) with time zone NOT NULL,
    updated_at timestamp(6) with time zone NOT NULL,
    collection_id uuid NOT NULL REFERENCES collections(id),
    variable_key varchar(150) NOT NULL,
    variable_value text,
    secret boolean NOT NULL,
    enabled boolean NOT NULL,
    CONSTRAINT uk_collection_variable_key UNIQUE (collection_id, variable_key)
);

CREATE INDEX idx_collection_variable_collection_id ON collection_variables (collection_id);

CREATE TABLE collection_auth (
    collection_id uuid NOT NULL PRIMARY KEY REFERENCES collections(id),
    auth_config_id uuid NOT NULL REFERENCES auth_configs(id),
    CONSTRAINT uk_collection_auth_config UNIQUE (auth_config_id)
);

CREATE TABLE environments (
    id uuid NOT NULL PRIMARY KEY,
    created_at timestamp(6) with time zone NOT NULL,
    updated_at timestamp(6) with time zone NOT NULL,
    workspace_id uuid NOT NULL REFERENCES workspaces(id),
    name varchar(150) NOT NULL,
    slug varchar(150) NOT NULL,
    description text,
    status varchar(30) NOT NULL,
    active boolean NOT NULL,
    created_by uuid NOT NULL REFERENCES users(id),
    CONSTRAINT uk_environment_workspace_slug UNIQUE (workspace_id, slug),
    CONSTRAINT chk_environments_status CHECK (status IN ('ACTIVE', 'INACTIVE'))
);

CREATE INDEX idx_environment_workspace_id ON environments (workspace_id);
CREATE INDEX idx_environment_created_by ON environments (created_by);

CREATE TABLE environment_variables (
    id uuid NOT NULL PRIMARY KEY,
    created_at timestamp(6) with time zone NOT NULL,
    updated_at timestamp(6) with time zone NOT NULL,
    environment_id uuid NOT NULL REFERENCES environments(id),
    variable_key varchar(150) NOT NULL,
    variable_value text,
    secret_value text,
    secret boolean NOT NULL,
    enabled boolean NOT NULL,
    CONSTRAINT uk_environment_variable_key UNIQUE (environment_id, variable_key)
);

CREATE INDEX idx_environment_variable_environment_id ON environment_variables (environment_id);
