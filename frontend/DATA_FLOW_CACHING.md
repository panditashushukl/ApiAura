# ApiAura Frontend Data Flow, Caching Strategy & State Ownership

## 1. Layered Architecture
1. **Interceptors (`core/interceptors/auth.interceptor.ts`)**: Attaches `withCredentials: true` for HttpOnly cookies, refreshes expired access tokens transparently once (shared in-flight observable via `AuthService.refreshToken()`), and resets session on unrecoverable 401.
2. **Centralized Cache (`core/data/api-cache.service.ts`)**: Scoped by `${userId}:${orgId}|${key}` so cross-user or cross-tenant leakage is impossible. Supports TTL, Stale-While-Revalidate (SWR), in-flight request deduplication, prefix invalidation, and full purge on logout / org switch.
3. **Data-Access Services (`AuthService`, `WorkspaceService`, `AdminService`, `AiChatService`)**: All HTTP calls are centralized here; components never invoke `HttpClient` directly.
4. **Reusable Table Infrastructure (`shared/data-table/`)**: Server-driven, container-query responsive table supporting offset and O(log N) keyset/cursor pagination, debounced search, whitelisted sorting, filters, column customization, and bounded row selection.

## 2. TTL & SWR Policies

| Resource Key Prefix | Policy | Fresh TTL | SWR Window | Invalidated By |
| :--- | :--- | ---: | ---: | :--- |
| `admin:permissions` | `CATALOG` | 5 min | 5 min | `createPermission`, `deletePermission` |
| `ai:models` | `CATALOG` | 5 min | 5 min | Session/context reset |
| `workspace:projects` | `LIST` | 60 s | 120 s | `createProject`, `updateProject`, `deleteProject` |
| `workspace:envs:{projectId}` | `LIST` | 60 s | 120 s | `create/update/deleteEnvironment` |
| `workspace:folders:{projectId}` | `LIST` | 60 s | 120 s | `create/update/deleteFolder` |
| `workspace:auditProjects` | `LIST` | 60 s | 120 s | `createProject`, `deleteProject` |
| `admin:roles` | `LIST` | 60 s | 120 s | `create/update/deleteRole` |
| `admin:orgs:*` | `LIST` | 60 s | 120 s | `create/update/deleteOrganization`, status change |
| `workspace:apis:{folderId}` | `OPERATIONAL` | 30 s | 60 s | `create/update/deleteApi`, `deleteFolder` |
| `admin:users` | `OPERATIONAL` | 30 s | 60 s | `create/update/deleteUser`, status change |
| `ai:sessions:{projectId}` | `OPERATIONAL` | 30 s | 60 s | `createSession`, `archiveSession` |
| `ai:usageSummary:*`, `ai:providerHealth` | `TELEMETRY` | 15 s | 30 s | Explicit refresh / context reset |

## 3. Never Cached
- Authentication endpoints (`/auth/login`, `/auth/register`, `/auth/refresh`, `/auth/logout`, `/auth/forgot-password`, `/auth/reset-password`)
- Passwords, secrets, live HTTP execution outputs (`/executions/*`), and SSE streams (`/messages/stream`)
- Deep server-paged log queries (managed by component query state + cancellation)
