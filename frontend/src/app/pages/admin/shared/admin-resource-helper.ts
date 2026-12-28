import {
  AdminOrganization,
  AdminPermission,
  AdminRole,
  AdminUser,
} from '../../../core/models/admin.models';

export type AdminSlice = 'users' | 'roles' | 'permissions' | 'organizations';
export type DetailType = 'user' | 'role' | 'permission' | 'organization';

export interface PermissionGroup {
  resource: string;
  displayName: string;
  description: string;
  permissions: AdminPermission[];
  grantedCount: number;
  totalCount: number;
}

export interface DeleteTarget {
  type: 'user' | 'role' | 'permission' | 'organization';
  id: string;
  name: string;
}

const RESOURCE_TITLES: Record<string, string> = {
  organization: 'Organisation Governance',
  organization_member: 'Organisation Members',
  user: 'User Management',
  role: 'Role & RBAC Security',
  permission: 'Permission Catalog',
  project: 'Projects',
  project_member: 'Project Members',
  collection: 'Collections & Folders',
  environment: 'Environments & Variables',
  api: 'API Requests & Endpoints',
  script: 'Pre/Post Scripts',
  test_case: 'Test Cases & Assertions',
  workflow: 'Workflows & Automation',
  monitor: 'Workflow Monitors',
  execution_log: 'Execution History Logs',
  audit_log: 'Activity & Change Audit Logs',
  ai: 'AI Copilot',
  '*': 'System Superuser Wildcard',
};

const RESOURCE_DESCRIPTIONS: Record<string, string> = {
  organization: 'Permissions to govern organization profiles, billing, and settings.',
  organization_member: 'Permissions to add, manage, and remove organization members.',
  user: 'Permissions to view, create, edit, and manage user accounts and profiles.',
  role: 'Permissions to define roles, configure permissions, and govern RBAC policies.',
  permission: 'Permissions to manage the global RBAC permission catalog.',
  project: 'Permissions to create, edit, import, export, and delete projects.',
  project_member: 'Permissions to add, update roles for, and remove project members.',
  collection: 'Permissions to organize API endpoints into collections and folders.',
  environment: 'Permissions to manage environments, global parameters, and secrets.',
  api: 'Permissions to create, modify, execute, and delete API requests.',
  script: 'Permissions to manage pre-request and post-response JavaScript scripts.',
  test_case: 'Permissions to build and execute automated test assertions.',
  workflow: 'Permissions to create and run chained multi-step API workflows.',
  monitor: 'Permissions to schedule, toggle, and manage workflow monitors.',
  execution_log: 'Permissions to view and clear HTTP execution history logs.',
  audit_log: 'Permissions to inspect and export project activity and change audit logs.',
  ai: 'Permissions to manage AI Copilot sessions and confirm or reject proposed actions.',
  '*': 'Full sovereign bypass across all platform resources and operations.',
};

const RESOURCE_ORDER = [
  'organization',
  'organization_member',
  'user',
  'role',
  'permission',
  'project',
  'project_member',
  'collection',
  'environment',
  'api',
  'script',
  'test_case',
  'workflow',
  'monitor',
  'execution_log',
  'audit_log',
  'ai',
  '*',
];

const ACTION_ORDER = ['read', 'create', 'update', 'delete', 'execute', 'assign', 'import', 'export', '*'];

export function formatResourceTitle(resource: string): string {
  if (!resource) return '';
  return RESOURCE_TITLES[resource.toLowerCase()] || resource.toUpperCase();
}

export function getResourceDescription(resource: string): string {
  if (!resource) return '';
  return RESOURCE_DESCRIPTIONS[resource.toLowerCase()] || `Permissions governing ${resource}.`;
}

export function isWildcardPermission(p?: AdminPermission | null): boolean {
  if (!p) return false;
  return (
    p.code === '*' ||
    p.resource === '*' ||
    p.action === '*' ||
    (p.name || '').toLowerCase().includes('wildcard') ||
    (p.code || '').toLowerCase() === 'all'
  );
}

export function groupPermissionsByResource(
  allPerms: AdminPermission[],
  rolePerms: AdminPermission[],
  rawQuery: string = '',
): PermissionGroup[] {
  const rolePermIds = new Set(rolePerms.map((p) => p.id));
  const query = (rawQuery || '').toLowerCase().trim();

  const groupsMap = new Map<string, AdminPermission[]>();
  for (const perm of allPerms) {
    if (isWildcardPermission(perm)) {
      continue;
    }
    if (query) {
      const matchesName = (perm.name || '').toLowerCase().includes(query);
      const matchesCode = (perm.code || '').toLowerCase().includes(query);
      const matchesResource = (perm.resource || '').toLowerCase().includes(query);
      const matchesAction = (perm.action || '').toLowerCase().includes(query);
      const matchesDesc = (perm.description || '').toLowerCase().includes(query);
      if (!matchesName && !matchesCode && !matchesResource && !matchesAction && !matchesDesc) {
        continue;
      }
    }

    const res = (perm.resource || 'other').toLowerCase();
    if (!groupsMap.has(res)) {
      groupsMap.set(res, []);
    }
    groupsMap.get(res)!.push(perm);
  }

  const sortedKeys = Array.from(groupsMap.keys()).sort((a, b) => {
    const idxA = RESOURCE_ORDER.indexOf(a.toLowerCase());
    const idxB = RESOURCE_ORDER.indexOf(b.toLowerCase());
    if (idxA !== -1 && idxB !== -1) return idxA - idxB;
    if (idxA !== -1) return -1;
    if (idxB !== -1) return 1;
    return a.localeCompare(b);
  });

  const result: PermissionGroup[] = [];
  for (const key of sortedKeys) {
    const perms = groupsMap.get(key)!;
    perms.sort((a, b) => {
      const actA = ACTION_ORDER.indexOf((a.action || '').toLowerCase());
      const actB = ACTION_ORDER.indexOf((b.action || '').toLowerCase());
      if (actA !== -1 && actB !== -1) return actA - actB;
      return (a.name || '').localeCompare(b.name || '');
    });

    const grantedCount = perms.filter((p) => rolePermIds.has(p.id)).length;
    result.push({
      resource: key,
      displayName: formatResourceTitle(key),
      description: getResourceDescription(key),
      permissions: perms,
      grantedCount,
      totalCount: perms.length,
    });
  }

  return result;
}

export function groupRoleDetailPermissions(perms: AdminPermission[]) {
  const groupsMap = new Map<string, AdminPermission[]>();
  for (const p of perms) {
    if (isWildcardPermission(p)) {
      continue;
    }
    const res = (p.resource || 'other').toLowerCase();
    if (!groupsMap.has(res)) {
      groupsMap.set(res, []);
    }
    groupsMap.get(res)!.push(p);
  }

  return Array.from(groupsMap.entries()).map(([resource, list]) => ({
    resource,
    displayName: formatResourceTitle(resource),
    permissions: list,
  }));
}

export function getOrgAdmin(org: AdminOrganization | null, allUsers: AdminUser[]): AdminUser | null {
  if (!org) return null;
  if (org.ownerId) {
    const match = allUsers.find((u) => u.id === org.ownerId);
    if (match) return match;
  }
  const orgAdmin = allUsers.find(
    (u) =>
      u.organizationId === org.id &&
      u.roles?.some(
        (r) =>
          r.toUpperCase() === 'ADMIN' ||
          r.toUpperCase() === 'SUPER_ADMIN' ||
          r.toUpperCase().includes('ADMIN'),
      ),
  );
  if (orgAdmin) return orgAdmin;

  return allUsers.find((u) => u.organizationId === org.id) || null;
}

export function getUserOrganizations(
  user: AdminUser | null | undefined,
): { id?: string; name: string; slug?: string }[] {
  if (!user) return [];
  if (user.organizations && user.organizations.length > 0) {
    return user.organizations;
  }
  if (user.organizationName) {
    return [{ id: user.organizationId, name: user.organizationName, slug: user.organizationSlug }];
  }
  return [];
}

/**
 * Returns WCAG-compliant semantic badge classes for organization or member statuses.
 */
export function getEntityStatusBadgeClass(status?: string): string {
  switch ((status || 'ACTIVE').toUpperCase()) {
    case 'ACTIVE':
      return 'bg-emerald-500/10 text-emerald-600 dark:text-emerald-400 border-emerald-500/20';
    case 'PENDING':
      return 'bg-amber-500/10 text-amber-600 dark:text-amber-400 border-amber-500/25';
    case 'SUSPENDED':
      return 'bg-rose-500/10 text-rose-600 dark:text-rose-400 border-rose-500/20';
    case 'INACTIVE':
    case 'ARCHIVED':
    default:
      return 'bg-subtle text-muted border-app';
  }
}

/**
 * Validates that an external URL uses HTTP or HTTPS before binding to links or image sources.
 */
export function getSafeHttpUrl(rawUrl?: string | null): string | null {
  if (!rawUrl) return null;
  const trimmed = rawUrl.trim();
  if (/^https?:\/\//i.test(trimmed)) {
    return trimmed;
  }
  return null;
}

/**
 * Converts a display name into a backend-safe alphanumeric-and-hyphen slug.
 */
export function slugifyOrganizationName(text: string): string {
  return text
    .toLowerCase()
    .trim()
    .replace(/[^a-z0-9\s-]/g, '')
    .replace(/[\s-]+/g, '-')
    .replace(/^-+|-+$/g, '');
}

