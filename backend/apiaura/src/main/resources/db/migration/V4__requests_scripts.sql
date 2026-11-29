-- V4: API requests, auth mapping, headers, parameters, and request scripts

CREATE TABLE api_requests (
    id uuid NOT NULL PRIMARY KEY,
    created_at timestamp(6) with time zone NOT NULL,
    updated_at timestamp(6) with time zone NOT NULL,
    collection_id uuid NOT NULL REFERENCES collections(id),
    folder_id uuid REFERENCES collection_folders(id),
    parent_request_id uuid REFERENCES api_requests(id),
    name varchar(150) NOT NULL,
    method varchar(20) NOT NULL,
    url text NOT NULL,
    description text,
    documentation text,
    body_type varchar(30) NOT NULL,
    body text,
    enabled boolean NOT NULL,
    created_by uuid NOT NULL REFERENCES users(id),
    CONSTRAINT chk_api_requests_method CHECK (method IN ('GET', 'POST', 'PUT', 'PATCH', 'DELETE', 'HEAD', 'OPTIONS')),
    CONSTRAINT chk_api_requests_body_type CHECK (body_type IN ('NONE', 'JSON', 'FORM_DATA', 'URL_ENCODED', 'RAW', 'XML'))
);

CREATE INDEX idx_api_request_collection_id ON api_requests (collection_id);
CREATE INDEX idx_api_request_folder_id ON api_requests (folder_id);
CREATE INDEX idx_api_request_parent_id ON api_requests (parent_request_id);
CREATE INDEX idx_api_request_created_by ON api_requests (created_by);

CREATE TABLE request_auth (
    request_id uuid NOT NULL PRIMARY KEY REFERENCES api_requests(id),
    auth_config_id uuid NOT NULL REFERENCES auth_configs(id),
    CONSTRAINT uk_request_auth_config UNIQUE (auth_config_id)
);

CREATE TABLE request_headers (
    id uuid NOT NULL PRIMARY KEY,
    request_id uuid NOT NULL REFERENCES api_requests(id),
    header_key varchar(255) NOT NULL,
    header_value text,
    enabled boolean NOT NULL,
    secret boolean NOT NULL,
    sort_order integer NOT NULL
);

CREATE INDEX idx_request_header_request_id ON request_headers (request_id);

CREATE TABLE query_parameters (
    id uuid NOT NULL PRIMARY KEY,
    request_id uuid NOT NULL REFERENCES api_requests(id),
    param_key varchar(255) NOT NULL,
    param_value text,
    enabled boolean NOT NULL,
    sort_order integer NOT NULL
);

CREATE INDEX idx_query_parameter_request_id ON query_parameters (request_id);

CREATE TABLE path_parameters (
    id uuid NOT NULL PRIMARY KEY,
    request_id uuid NOT NULL REFERENCES api_requests(id),
    param_key varchar(255) NOT NULL,
    param_value text,
    enabled boolean NOT NULL,
    sort_order integer NOT NULL
);

CREATE INDEX idx_path_parameter_request_id ON path_parameters (request_id);

CREATE TABLE pre_request_scripts (
    request_id uuid NOT NULL PRIMARY KEY REFERENCES api_requests(id),
    created_at timestamp(6) with time zone NOT NULL,
    updated_at timestamp(6) with time zone NOT NULL,
    enabled boolean NOT NULL,
    script text NOT NULL
);

CREATE INDEX idx_pre_script_request ON pre_request_scripts (request_id);

CREATE TABLE post_request_scripts (
    request_id uuid NOT NULL PRIMARY KEY REFERENCES api_requests(id),
    created_at timestamp(6) with time zone NOT NULL,
    updated_at timestamp(6) with time zone NOT NULL,
    enabled boolean NOT NULL,
    script text NOT NULL
);

CREATE INDEX idx_post_script_request ON post_request_scripts (request_id);
