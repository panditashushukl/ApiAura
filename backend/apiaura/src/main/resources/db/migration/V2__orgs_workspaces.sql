-- V2: Organizations, invitations, workspaces, and deferred org foreign keys

CREATE TABLE organizations (
    id uuid NOT NULL PRIMARY KEY,
    created_at timestamp(6) with time zone NOT NULL,
    updated_at timestamp(6) with time zone NOT NULL,
    name varchar(150) NOT NULL,
    slug varchar(150) NOT NULL,
    owner_id uuid NOT NULL REFERENCES users(id),
    CONSTRAINT uk_organization_slug UNIQUE (slug)
);

CREATE TABLE user_organizations (
    user_id uuid NOT NULL REFERENCES users(id),
    organization_id uuid NOT NULL REFERENCES organizations(id),
    PRIMARY KEY (user_id, organization_id)
);

-- Link users and roles to organizations now that organizations exists
ALTER TABLE users
    ADD CONSTRAINT fk_users_organization FOREIGN KEY (organization_id) REFERENCES organizations(id);

ALTER TABLE roles
    ADD CONSTRAINT fk_roles_organization FOREIGN KEY (organization_id) REFERENCES organizations(id);

CREATE TABLE organization_invitations (
    id uuid NOT NULL PRIMARY KEY,
    created_at timestamp(6) with time zone NOT NULL,
    updated_at timestamp(6) with time zone NOT NULL,
    organization_id uuid NOT NULL REFERENCES organizations(id),
    email varchar(255) NOT NULL,
    role_id uuid NOT NULL REFERENCES roles(id),
    invited_by uuid NOT NULL REFERENCES users(id),
    token varchar(1500) NOT NULL,
    token_hash varchar(64) NOT NULL,
    status varchar(30) NOT NULL,
    invited_at timestamp(6) with time zone NOT NULL,
    expires_at timestamp(6) with time zone NOT NULL,
    responded_at timestamp(6) with time zone,
    CONSTRAINT chk_org_invitations_status CHECK (status IN ('PENDING', 'ACCEPTED', 'REJECTED', 'EXPIRED', 'CANCELLED'))
);

CREATE INDEX idx_org_invitations_token_hash ON organization_invitations (token_hash);
CREATE INDEX idx_org_invitations_email ON organization_invitations (email);
CREATE INDEX idx_org_invitations_org_id ON organization_invitations (organization_id);

CREATE TABLE workspaces (
    id uuid NOT NULL PRIMARY KEY,
    created_at timestamp(6) with time zone NOT NULL,
    updated_at timestamp(6) with time zone NOT NULL,
    organization_id uuid REFERENCES organizations(id),
    name varchar(150) NOT NULL,
    slug varchar(150) NOT NULL,
    description varchar(500),
    status varchar(30) NOT NULL,
    created_by uuid NOT NULL REFERENCES users(id),
    CONSTRAINT uk_workspace_org_slug UNIQUE (organization_id, slug),
    CONSTRAINT chk_workspaces_status CHECK (status IN ('ACTIVE', 'ARCHIVED'))
);

CREATE TABLE workspace_members (
    id uuid NOT NULL PRIMARY KEY,
    created_at timestamp(6) with time zone NOT NULL,
    updated_at timestamp(6) with time zone NOT NULL,
    workspace_id uuid NOT NULL REFERENCES workspaces(id),
    user_id uuid NOT NULL REFERENCES users(id),
    status varchar(30) NOT NULL,
    invited_by uuid REFERENCES users(id),
    joined_at timestamp(6) with time zone,
    CONSTRAINT uk_workspace_user UNIQUE (workspace_id, user_id)
);
