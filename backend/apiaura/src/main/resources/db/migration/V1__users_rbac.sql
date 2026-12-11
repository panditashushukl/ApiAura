-- V1: Core users, organizations, organization memberships, roles, permissions, and RBAC mappings

CREATE TABLE users (
    id uuid NOT NULL PRIMARY KEY,
    created_at timestamp(6) with time zone NOT NULL,
    updated_at timestamp(6) with time zone NOT NULL,
    name varchar(100) NOT NULL,
    email varchar(255) NOT NULL,
    password_hash varchar(255) NOT NULL,
    mobile_number varchar(30),
    status varchar(30) NOT NULL DEFAULT 'PENDING',
    last_login_at timestamp(6) with time zone,
    CONSTRAINT uk_users_email UNIQUE (email),
    CONSTRAINT chk_users_status CHECK (status IN ('ACTIVE', 'INACTIVE', 'SUSPENDED', 'PENDING'))
);

CREATE INDEX idx_users_email ON users (email);

CREATE TABLE organizations (
    id uuid NOT NULL PRIMARY KEY,
    created_at timestamp(6) with time zone NOT NULL,
    updated_at timestamp(6) with time zone NOT NULL,
    name varchar(150) NOT NULL,
    legal_name varchar(200),
    slug varchar(150) NOT NULL,
    description varchar(1000),
    email varchar(255),
    phone varchar(30),
    website_url varchar(255),
    logo_url varchar(500),
    industry varchar(100),
    company_size varchar(30),
    tax_id varchar(100),
    registration_number varchar(100),
    address_line1 varchar(255),
    address_line2 varchar(255),
    city varchar(100),
    state varchar(100),
    postal_code varchar(20),
    country varchar(100),
    timezone varchar(64),
    owner_id uuid NOT NULL REFERENCES users(id),
    status varchar(30) NOT NULL DEFAULT 'ACTIVE',
    CONSTRAINT uk_organizations_slug UNIQUE (slug),
    CONSTRAINT chk_organizations_status CHECK (status IN ('ACTIVE', 'INACTIVE', 'SUSPENDED', 'ARCHIVED'))
);

CREATE INDEX idx_organizations_owner_id ON organizations (owner_id);
CREATE INDEX idx_organizations_email ON organizations (email);

CREATE TABLE organization_members (
    id uuid NOT NULL PRIMARY KEY,
    created_at timestamp(6) with time zone NOT NULL,
    updated_at timestamp(6) with time zone NOT NULL,
    organization_id uuid NOT NULL REFERENCES organizations(id) ON DELETE CASCADE,
    user_id uuid NOT NULL REFERENCES users(id) ON DELETE CASCADE,
    status varchar(30) NOT NULL DEFAULT 'ACTIVE',
    is_default boolean NOT NULL DEFAULT false,
    invited_by uuid REFERENCES users(id) ON DELETE SET NULL,
    joined_at timestamp(6) with time zone,
    CONSTRAINT uk_organization_member UNIQUE (organization_id, user_id),
    CONSTRAINT chk_organization_members_status CHECK (status IN ('ACTIVE', 'INACTIVE', 'SUSPENDED', 'PENDING'))
);

CREATE INDEX idx_organization_members_org_id ON organization_members (organization_id);
CREATE INDEX idx_organization_members_user_id ON organization_members (user_id);

CREATE TABLE roles (
    id uuid NOT NULL PRIMARY KEY,
    created_at timestamp(6) with time zone NOT NULL,
    updated_at timestamp(6) with time zone NOT NULL,
    name varchar(100) NOT NULL,
    code varchar(100) NOT NULL,
    description varchar(500),
    system_role boolean NOT NULL DEFAULT false,
    organization_id uuid REFERENCES organizations(id) ON DELETE CASCADE,
    CONSTRAINT chk_roles_system_scope CHECK (NOT system_role OR organization_id IS NULL)
);

CREATE UNIQUE INDEX uk_roles_system_code ON roles (code) WHERE organization_id IS NULL;
CREATE UNIQUE INDEX uk_roles_org_code ON roles (organization_id, code) WHERE organization_id IS NOT NULL;
CREATE INDEX idx_roles_organization_id ON roles (organization_id);

CREATE TABLE permissions (
    id uuid NOT NULL PRIMARY KEY,
    created_at timestamp(6) with time zone NOT NULL,
    updated_at timestamp(6) with time zone NOT NULL,
    name varchar(150) NOT NULL,
    code varchar(150) NOT NULL,
    resource varchar(100),
    action varchar(100),
    description varchar(500),
    CONSTRAINT uk_permissions_code UNIQUE (code)
);

CREATE INDEX idx_permissions_resource_action ON permissions (resource, action);

CREATE TABLE member_roles (
    id uuid NOT NULL PRIMARY KEY,
    created_at timestamp(6) with time zone NOT NULL,
    updated_at timestamp(6) with time zone NOT NULL,
    member_id uuid NOT NULL REFERENCES organization_members(id) ON DELETE CASCADE,
    role_id uuid NOT NULL REFERENCES roles(id) ON DELETE CASCADE,
    assigned_at timestamp(6) with time zone NOT NULL,
    assigned_by uuid REFERENCES users(id) ON DELETE SET NULL,
    CONSTRAINT uk_member_role UNIQUE (member_id, role_id)
);

CREATE INDEX idx_member_roles_member_id ON member_roles (member_id);
CREATE INDEX idx_member_roles_role_id ON member_roles (role_id);

CREATE TABLE role_permissions (
    id uuid NOT NULL PRIMARY KEY,
    created_at timestamp(6) with time zone NOT NULL,
    updated_at timestamp(6) with time zone NOT NULL,
    role_id uuid NOT NULL REFERENCES roles(id) ON DELETE CASCADE,
    permission_id uuid NOT NULL REFERENCES permissions(id) ON DELETE CASCADE,
    assigned_at timestamp(6) with time zone NOT NULL,
    CONSTRAINT uk_role_permission UNIQUE (role_id, permission_id)
);

CREATE INDEX idx_role_permissions_role_id ON role_permissions (role_id);
CREATE INDEX idx_role_permissions_permission_id ON role_permissions (permission_id);
