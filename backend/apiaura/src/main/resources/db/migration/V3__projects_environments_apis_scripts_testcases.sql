-- V3: Projects, project members, environments, folders, APIs, test cases, and scripts

CREATE TABLE projects (
    id uuid NOT NULL PRIMARY KEY,
    created_at timestamp(6) with time zone NOT NULL,
    updated_at timestamp(6) with time zone NOT NULL,
    name varchar(150) NOT NULL,
    description varchar(1000),
    base_url varchar(500),
    organization_id uuid REFERENCES organizations(id) ON DELETE CASCADE,
    created_by uuid REFERENCES users(id) ON DELETE SET NULL
);

CREATE INDEX idx_projects_organization_id ON projects (organization_id);
CREATE INDEX idx_projects_created_by ON projects (created_by);

CREATE TABLE project_members (
    id uuid NOT NULL PRIMARY KEY,
    created_at timestamp(6) with time zone NOT NULL,
    updated_at timestamp(6) with time zone NOT NULL,
    project_id uuid NOT NULL REFERENCES projects(id) ON DELETE CASCADE,
    user_id uuid NOT NULL REFERENCES users(id) ON DELETE CASCADE,
    role varchar(30) NOT NULL DEFAULT 'MEMBER',
    CONSTRAINT uk_project_member UNIQUE (project_id, user_id),
    CONSTRAINT chk_project_members_role CHECK (role IN ('OWNER', 'EDITOR', 'MEMBER', 'VIEWER'))
);

CREATE INDEX idx_project_members_project_id ON project_members (project_id);
CREATE INDEX idx_project_members_user_id ON project_members (user_id);

CREATE TABLE environments (
    id uuid NOT NULL PRIMARY KEY,
    created_at timestamp(6) with time zone NOT NULL,
    updated_at timestamp(6) with time zone NOT NULL,
    project_id uuid NOT NULL REFERENCES projects(id) ON DELETE CASCADE,
    name varchar(100) NOT NULL,
    description varchar(500),
    variables jsonb NOT NULL DEFAULT '{}'::jsonb,
    is_default boolean NOT NULL DEFAULT false,
    CONSTRAINT uk_environments_project_name UNIQUE (project_id, name)
);

CREATE INDEX idx_environments_project_id ON environments (project_id);

CREATE TABLE folders (
    id uuid NOT NULL PRIMARY KEY,
    created_at timestamp(6) with time zone NOT NULL,
    updated_at timestamp(6) with time zone NOT NULL,
    project_id uuid NOT NULL REFERENCES projects(id) ON DELETE CASCADE,
    parent_folder_id uuid REFERENCES folders(id) ON DELETE CASCADE,
    name varchar(150) NOT NULL,
    description varchar(500),
    sort_order integer NOT NULL DEFAULT 0
);

CREATE INDEX idx_folders_project_id ON folders (project_id);
CREATE INDEX idx_folders_parent_folder_id ON folders (parent_folder_id);

CREATE TABLE apis (
    id uuid NOT NULL PRIMARY KEY,
    created_at timestamp(6) with time zone NOT NULL,
    updated_at timestamp(6) with time zone NOT NULL,
    folder_id uuid NOT NULL REFERENCES folders(id) ON DELETE CASCADE,
    name varchar(150) NOT NULL,
    description varchar(1000),
    method varchar(16) NOT NULL,
    url varchar(2000) NOT NULL,
    headers jsonb,
    query_params jsonb,
    body text,
    auth_config jsonb,
    sort_order integer NOT NULL DEFAULT 0,
    CONSTRAINT chk_apis_method CHECK (method IN ('GET', 'POST', 'PUT', 'PATCH', 'DELETE', 'HEAD', 'OPTIONS'))
);

CREATE INDEX idx_apis_folder_id ON apis (folder_id);

CREATE TABLE test_cases (
    id uuid NOT NULL PRIMARY KEY,
    created_at timestamp(6) with time zone NOT NULL,
    updated_at timestamp(6) with time zone NOT NULL,
    api_id uuid NOT NULL REFERENCES apis(id) ON DELETE CASCADE,
    name varchar(150) NOT NULL,
    description varchar(1000),
    expected_status integer,
    assertions jsonb,
    input_overrides jsonb,
    enabled boolean NOT NULL DEFAULT true
);

CREATE INDEX idx_test_cases_api_id ON test_cases (api_id);

CREATE TABLE scripts (
    id uuid NOT NULL PRIMARY KEY,
    created_at timestamp(6) with time zone NOT NULL,
    updated_at timestamp(6) with time zone NOT NULL,
    project_id uuid REFERENCES projects(id) ON DELETE CASCADE,
    folder_id uuid REFERENCES folders(id) ON DELETE CASCADE,
    api_id uuid REFERENCES apis(id) ON DELETE CASCADE,
    type varchar(30) NOT NULL,
    language varchar(30) NOT NULL DEFAULT 'JAVASCRIPT',
    content text NOT NULL,
    enabled boolean NOT NULL DEFAULT true,
    CONSTRAINT chk_scripts_type CHECK (type IN ('PRE_REQUEST', 'POST_RESPONSE')),
    CONSTRAINT chk_scripts_single_owner CHECK (
        (CASE WHEN project_id IS NOT NULL THEN 1 ELSE 0 END) +
        (CASE WHEN folder_id IS NOT NULL THEN 1 ELSE 0 END) +
        (CASE WHEN api_id IS NOT NULL THEN 1 ELSE 0 END) = 1
    )
);

CREATE INDEX idx_scripts_project_id ON scripts (project_id);
CREATE INDEX idx_scripts_folder_id ON scripts (folder_id);
CREATE INDEX idx_scripts_api_id ON scripts (api_id);
