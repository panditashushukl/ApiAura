-- V8: Remove obsolete workspace_member permissions and add permissions aligned with current ApiAura modules

-- Delete obsolete workspace_member permissions (cascades to role_permissions)
DELETE FROM permissions
WHERE resource = 'workspace_member'
   OR code LIKE 'workspace_member:%';

-- Seed new project-aligned permissions idempotently
INSERT INTO permissions (id, created_at, updated_at, name, code, resource, action, description)
VALUES
    -- Projects
    (gen_random_uuid(), now(), now(), 'Create Project', 'project:create', 'project', 'create', 'Allows creating projects'),
    (gen_random_uuid(), now(), now(), 'Read Project', 'project:read', 'project', 'read', 'Allows viewing project details'),
    (gen_random_uuid(), now(), now(), 'Update Project', 'project:update', 'project', 'update', 'Allows modifying project settings'),
    (gen_random_uuid(), now(), now(), 'Delete Project', 'project:delete', 'project', 'delete', 'Allows deleting projects'),
    (gen_random_uuid(), now(), now(), 'Import Project Collection', 'project:import', 'project', 'import', 'Allows importing Postman or OpenAPI definitions into a project'),
    (gen_random_uuid(), now(), now(), 'Export Project Collection', 'project:export', 'project', 'export', 'Allows exporting project collections'),

    -- Project Members
    (gen_random_uuid(), now(), now(), 'Add Project Member', 'project_member:create', 'project_member', 'create', 'Allows adding members to a project'),
    (gen_random_uuid(), now(), now(), 'Read Project Member', 'project_member:read', 'project_member', 'read', 'Allows viewing project members'),
    (gen_random_uuid(), now(), now(), 'Update Project Member', 'project_member:update', 'project_member', 'update', 'Allows modifying project member roles'),
    (gen_random_uuid(), now(), now(), 'Remove Project Member', 'project_member:delete', 'project_member', 'delete', 'Allows removing members from a project'),

    -- Execution actions on existing modules
    (gen_random_uuid(), now(), now(), 'Execute API', 'api:execute', 'api', 'execute', 'Allows executing HTTP requests and saved APIs'),
    (gen_random_uuid(), now(), now(), 'Execute Test Case', 'test_case:execute', 'test_case', 'execute', 'Allows running automated test suites'),
    (gen_random_uuid(), now(), now(), 'Execute Workflow', 'workflow:execute', 'workflow', 'execute', 'Allows executing multi-step API workflows'),

    -- Scripts
    (gen_random_uuid(), now(), now(), 'Create Script', 'script:create', 'script', 'create', 'Allows creating pre-request and post-response scripts'),
    (gen_random_uuid(), now(), now(), 'Read Script', 'script:read', 'script', 'read', 'Allows viewing scripts'),
    (gen_random_uuid(), now(), now(), 'Update Script', 'script:update', 'script', 'update', 'Allows modifying scripts'),
    (gen_random_uuid(), now(), now(), 'Delete Script', 'script:delete', 'script', 'delete', 'Allows deleting scripts'),

    -- Workflow Monitors
    (gen_random_uuid(), now(), now(), 'Create Monitor', 'monitor:create', 'monitor', 'create', 'Allows creating scheduled workflow monitors'),
    (gen_random_uuid(), now(), now(), 'Read Monitor', 'monitor:read', 'monitor', 'read', 'Allows viewing scheduled workflow monitors'),
    (gen_random_uuid(), now(), now(), 'Update Monitor', 'monitor:update', 'monitor', 'update', 'Allows enabling, disabling, or updating monitors'),
    (gen_random_uuid(), now(), now(), 'Delete Monitor', 'monitor:delete', 'monitor', 'delete', 'Allows deleting scheduled workflow monitors'),

    -- Execution Logs
    (gen_random_uuid(), now(), now(), 'Read Execution Log', 'execution_log:read', 'execution_log', 'read', 'Allows viewing HTTP execution history logs'),
    (gen_random_uuid(), now(), now(), 'Delete Execution Log', 'execution_log:delete', 'execution_log', 'delete', 'Allows clearing project execution history logs'),

    -- Audit Logs
    (gen_random_uuid(), now(), now(), 'Read Audit Log', 'audit_log:read', 'audit_log', 'read', 'Allows viewing project activity and change audit logs'),
    (gen_random_uuid(), now(), now(), 'Export Audit Log', 'audit_log:export', 'audit_log', 'export', 'Allows exporting audit logs as CSV'),

    -- AI Copilot
    (gen_random_uuid(), now(), now(), 'Create AI Session', 'ai:create', 'ai', 'create', 'Allows creating AI sessions and sending prompts'),
    (gen_random_uuid(), now(), now(), 'Read AI Session', 'ai:read', 'ai', 'read', 'Allows viewing AI sessions and proposed actions'),
    (gen_random_uuid(), now(), now(), 'Delete AI Session', 'ai:delete', 'ai', 'delete', 'Allows archiving AI sessions'),
    (gen_random_uuid(), now(), now(), 'Execute AI Action', 'ai:execute', 'ai', 'execute', 'Allows confirming or rejecting pending AI tool actions')
ON CONFLICT (code) DO NOTHING;

-- Grant all newly added permissions to system SUPER_ADMIN and ADMIN roles
INSERT INTO role_permissions (id, created_at, updated_at, role_id, permission_id, assigned_at)
SELECT gen_random_uuid(), now(), now(), r.id, p.id, now()
FROM roles r
CROSS JOIN permissions p
WHERE r.system_role = true
  AND r.organization_id IS NULL
  AND r.code IN ('SUPER_ADMIN', 'ADMIN')
ON CONFLICT (role_id, permission_id) DO NOTHING;

-- Grant project:read to system GUEST role alongside existing read baseline
INSERT INTO role_permissions (id, created_at, updated_at, role_id, permission_id, assigned_at)
SELECT gen_random_uuid(), now(), now(), r.id, p.id, now()
FROM roles r
JOIN permissions p ON p.code = 'project:read'
WHERE r.system_role = true
  AND r.organization_id IS NULL
  AND r.code = 'GUEST'
ON CONFLICT (role_id, permission_id) DO NOTHING;
