# ApiAura

**AI-Native API Development, Testing, Automation, and RBAC Governance Platform**

ApiAura is a full-stack API engineering workspace built with **Spring Boot 4 (Java 21)**, **PostgreSQL**, and **Angular 22**. It combines Postman-style API collection management, environment/secret interpolation, live HTTP execution with SSRF protection, sandboxed JavaScript pre/post-request scripting, automated assertion suites, multi-step API workflows, a Google Gemini-powered AI assistant with risk-tiered human confirmation, and multi-tenant organization & role-based access control (RBAC) governance.

---

## Table of Contents

- [What This Project Can Do](#what-this-project-can-do)
- [Technology Stack](#technology-stack)
- [Architecture & Project Structure](#architecture--project-structure)
- [Security & Design Principles](#security--design-principles)
- [Getting Started](#getting-started)
- [API Overview & Postman Collection](#api-overview--postman-collection)
- [Testing & Build Verification](#testing--build-verification)
- [Current Status & Roadmap](#current-status--roadmap)
- [Additional Documentation](#additional-documentation)

---

## What This Project Can Do

### 1. Identity, Cookie-Driven Authentication & Account Recovery
- **Registration & Onboarding:** New users register via `/api/v1/auth/register`, automatically receive the `GUEST` role, and get a default `"My Workspace"`, `"My Collection"`, and sample `GET` request scaffolded out of the box.
- **Pure HttpOnly Cookie Sessions & Bearer JWT Support:** Login and registration issue short-lived JWT access tokens and rotating/revocable refresh tokens (stored as SHA-256 hashes in PostgreSQL) via `HttpOnly`, `SameSite=Lax` cookies (`accessToken`, `refreshToken`). The backend filter also accepts `Authorization: Bearer <token>` headers for CLI and Postman clients.
- **Session Lifecycle:** Supports token refresh (`/api/v1/auth/refresh`), single-session logout (`/api/v1/auth/logout`), and global revocation across all devices (`/api/v1/auth/logout-all`).
- **Password Recovery & Updates:** Authenticated users can change passwords (`/api/v1/users/me/change-password`), and unauthenticated users can request a single-use, 1-hour expiring reset link (`/api/v1/auth/forgot-password` & `/reset-password`) dispatched via HTML email (or logged to console when SMTP is disabled).

### 2. Multi-Tenant Organizations, Invitations & RBAC Governance
- **Multi-Organization Support:** Users can create organizations (automatically becoming owner and `ADMIN`), belong to multiple organizations, and switch their active organization from the top navigation bar or profile settings.
- **Encrypted Email Invitations:** Organization admins/owners and `SUPER_ADMIN` users can invite members with specific roles via `/api/v1/organizations/{organizationId}/invitations`. Tokens are encrypted with **AES-256-GCM**, hashed with SHA-256 for indexed lookup, expire after 7 days, and support verification, acceptance, rejection, cancellation, and combined invite-acceptance + registration.
- **Workspaces & Membership:** Supports personal and organization-scoped workspaces (`/api/v1/workspaces`) with workspace-level member management (`/api/v1/workspaces/{workspaceId}/members`).
- **Fine-Grained RBAC:** Ships with **36 canonical permissions** (wildcard `*` plus `create`, `read`, `update`, and `delete` across 9 resources: `organization`, `collection`, `environment`, `api`, `workflow`, `user`, `role`, `workspace_member`, `test_case`), system roles (`SUPER_ADMIN`, `ADMIN`, `GUEST`), and custom role creation with per-permission granting/revocation.
- **Admin Governance Console (`/admin`):** Angular Material-powered administration interface for managing users, roles, permission matrices, organizations, and invitations.

### 3. API Collections, Requests & Environments *(Backend)*
- **Collection Hierarchy:** Workspace-scoped collections, nested folders (`CollectionFolder`), and collection-level variables (`CollectionVariable`).
- **Rich HTTP Request Modeling:** Full CRUD for requests (`/api/v1/collections/{collectionId}/requests`, `/api/v1/requests/{requestId}`) supporting `GET`, `POST`, `PUT`, `PATCH`, `DELETE`, `HEAD`, `OPTIONS`, body types (`NONE`, `JSON`, `FORM_DATA`, `URL_ENCODED`, `RAW`, `XML`), plus dedicated endpoints for headers, query parameters, and path parameters.
- **Environments & Secret Variables:** Workspace environments (`/api/v1/workspaces/{workspaceId}/environments`) with activate/deactivate toggles and regular/secret variables. Supports `{{variable}}` interpolation where environment variables override collection variables.
- **Request Authentication:** Supports `NONE`, `BASIC`, `BEARER`, and header-based `API_KEY` authentication (`OAUTH2` enum is defined for upcoming support).

### 4. Execution Engine, Sandboxed Scripting & History *(Backend)*
- **Live HTTP Runner:** Executes configured requests (`POST /api/v1/requests/{requestId}/execute`) using Java's `HttpClient` with variable substitution, redirect handling, 30-second request timeout, and full execution capture (status code, latency, response size, headers, body, and errors).
- **SSRF Guardrails:** `UrlSecurityValidator` restricts schemes to `http`/`https` and blocks loopback, link-local, site-local, and private IPv4/IPv6 (`fc00::/7`) targets when `API_EXECUTION_ALLOW_LOCAL_DEVELOPMENT=false`.
- **Sandboxed Pre/Post-Request Scripts:** Powered by **GraalVM Polyglot JavaScript (`graaljs`)** with `HostAccess.NONE`, host class lookup disabled, no filesystem I/O, no native access, and no thread creation. Scripts interact safely through `request`, `response`, and `api.variables.{get,set,remove}`.
- **Execution History:** Paginated request execution history (`/api/v1/history`) filterable by request ID or `ExecutionStatus`, with detailed inspection and deletion.

### 5. Automated Testing & Workflows *(Backend)*
- **Test Suites & Assertions:** Evaluates saved `RequestExecution` records (`POST /api/v1/test-suites/{testSuiteId}/execute`) against 9 assertion types:
  - `STATUS_CODE_EQUALS`, `RESPONSE_TIME_LESS_THAN`
  - `BODY_CONTAINS`, `BODY_NOT_CONTAINS`
  - `HEADER_EXISTS`, `HEADER_EQUALS`
  - `JSON_PATH_EXISTS`, `JSON_PATH_EQUALS`, `JSON_PATH_CONTAINS`
- **Multi-Step Workflows:** Chains API requests in ordered steps (`/api/v1/workspaces/{workspaceId}/workflows`, `/api/v1/workflows/{workflowId}/execute`), supporting `continueOnFailure` and JSON response extraction (`extractPath` -> `extractVariable`) passed into subsequent steps.

### 6. AI Assistant with Risk-Tiered Action Governance *(Backend)*
- **Workspace AI Chat Sessions:** Persistent chat sessions and message history (`/api/v1/ai/workspaces/{workspaceId}/sessions`) backed by the `AiProvider` abstraction and **Google Gemini** (`GeminiAiProvider`) using function calling.
- **Registered Tools:** Includes `create_api_request` and `execute_api_request`, invoking application services directly so workspace authorization and validation remain enforced.
- **Risk Classification & Confirmation:** `AiRiskClassifier` categorizes tools into `LOW`, `MEDIUM`, `HIGH`, and `CRITICAL` risk tiers. Medium/high/critical actions (such as executing live HTTP calls) create pending `AiAction` records requiring explicit confirmation (`/api/v1/ai/actions/{actionId}/confirm` or `/reject`).

### 7. Observability, Audit Logs & CLI Seeding
- **Audit Trails:** Workspace-scoped and user-scoped audit log retrieval (`/api/v1/workspaces/{workspaceId}/audit-logs`, `/api/v1/audit-logs/user/{userId}`).
- **Distributed Tracing & Structured Logging:** `MdcTracingFilter` reads or generates `X-Trace-ID` / W3C `traceparent` headers and populates SLF4J MDC (`traceId`, `spanId`, `userId`, `httpMethod`, `requestUri`, `clientIp`) into async rolling log files and Logstash JSON logs (`prod`/`staging`/`json` Spring profiles).
- **Opt-In CLI Database Seeder:** Controlled via `--seed`, `--exit`, and `--admin-*` CLI arguments (never runs implicitly on normal boot).

---

## Technology Stack

### Currently Used

| Layer | Technologies |
| :--- | :--- |
| **Backend Core** | Java 21, Spring Boot `4.1.1`, Spring Web, Spring Validation, Spring Boot Actuator, Spring DevTools, Lombok (`1.18.36`), Maven Wrapper (`./mvnw`) |
| **Data & Persistence** | PostgreSQL (`org.postgresql:postgresql`), Spring Data JPA / Hibernate (`ddl-auto=update`) |
| **Security & Crypto** | Spring Security (Stateless JWT + Method Security `@PreAuthorize`), JJWT (`0.12.6`), BCrypt password hashing, AES-256-GCM invitation encryption & SHA-256 token hashing (`javax.crypto` / `MessageDigest`) |
| **AI & Scripting Engines** | Google Gemini REST API (`generateContent` with function declarations, `gemini-flash-latest` default), GraalVM Polyglot JS (`24.1.0`) |
| **Email & Logging** | Spring Mail (`JavaMailSender` with SMTP & HTML templates), Logback + `logstash-logback-encoder` (`7.4`) |
| **Frontend Core** | Angular `22.2.x` (Standalone components, Signals, `provideAppInitializer`, functional guards/interceptors), TypeScript `~6.0.2`, RxJS `~7.8.0` |
| **UI & Styling** | Tailwind CSS `4.1.12` (`@tailwindcss/postcss`), Angular Material & CDK `22.2.5`, custom **Bhagwa** ("Royal Kesariya & Obsidian / Porcelain Pearl") WCAG 2.1 AA theme |
| **Testing & Tooling** | Vitest `^5.0.0`, jsdom `^30.0.0`, Prettier `^3.8.1`, JUnit / Spring Boot Starter Test / Spring Security Test, Postman collection |

### Planned / In-Progress Additions

- **Frontend API Studio Modules:** Dedicated Angular screens for `/apis` (Collections & Request Runner), `/environments` (Environment & Secret Variables), `/workflows` (Workflow Builder), `/audit` (Audit Logs), `/telemetry` (System Telemetry), `/invite/accept` (Invitation Acceptance page), global `Cmd+K` command search, and the AI Chat workspace UI (navigation architecture specified in [agents/topbarNavBarSidebar.md](agents/topbarNavBarSidebar.md)).
- **Expanded AI Tooling & RBAC Wiring:** Additional AI tools already modeled in `AiRiskClassifier` (`generate_api_test`, `configure_api_request`, `create_workflow`, `debug_execution`), connecting `AiPermissionService` to `RbacService`, completing tool execution inside `AiActionServiceImpl.confirm()`, and supporting additional `AiProvider` implementations beyond Gemini.
- **Additional Request Auth Modes:** `AuthType.OAUTH2` execution and query-parameter `API_KEY` authentication in `ApiExecutionServiceImpl`.
- **Workflow Execution Linking:** Injecting `RequestExecutionRepository` in `WorkflowServiceImpl` to persist step-to-request execution references.
- **Production Hardening & E2E Testing:** Enabling `Secure` flag on auth cookies for HTTPS production deployments, adding an end-to-end test framework to the Angular frontend, and shipping structured JSON logs to Logstash / ELK / Vector / Loki (already pre-configured in `logback-spring.xml`).

---

## Architecture & Project Structure

```text
ApiAura/
├── AGENTS.md                        # Core architectural invariants & UI/auth rules
├── agents/                          # Engineering & design system specifications
│   ├── authFlow.md                  # Cookie-driven session & signal state spec
│   ├── colorsGuide.md               # Bhagwa WCAG 2.1 AA color & component token guide
│   └── topbarNavBarSidebar.md       # Tri-level shell navigation blueprint
├── backend/apiaura/                 # Spring Boot 4 / Java 21 backend application
│   ├── pom.xml
│   ├── .env.example
│   ├── logs/                        # Rolling plain-text, error, and JSON logs
│   └── src/main/java/com/apiaura/apiaura/
│       ├── api/                     # Collections, environments, requests, history, workflows
│       ├── engine/                  # Execution runner, GraalJS scripting, assertions, Gemini AI
│       ├── foundation/              # Audit logs, security/JWT, CORS, MDC tracing, email, errors
│       ├── identity/                # Auth, users, roles, permissions, CLI admin seeder
│       └── org/                     # Organizations, encrypted invitations, workspaces, members
├── frontend/                        # Angular 22 + Tailwind v4 + Angular Material SPA
│   ├── package.json
│   ├── .env.example
│   ├── scripts/set-env.mjs          # Generates src/environments/environment*.ts from .env
│   └── src/app/
│       ├── components/              # Topbar, Sidebar, Logo, AuthModal
│       ├── core/                    # Auth & Admin services, guards, HTTP interceptor, theme
│       └── pages/                   # Admin console, Profile settings, Reset password
├── cli_commands/cli_commands.md     # Backend CLI seeding & startup flags reference
├── diagrams/er.md                   # Mermaid Entity-Relationship database diagram
├── documentation/                   # Additional documentation directory
└── postman/                         # Postman collection for Auth, RBAC & Invitations
```

---

## Security & Design Principles

- **Zero Browser Storage for Auth:** Per [AGENTS.md](AGENTS.md) and [agents/authFlow.md](agents/authFlow.md), the frontend **never** stores `accessToken`, `refreshToken`, or user profiles in `localStorage` or `sessionStorage`. Auth state lives strictly in Angular Signals (`AuthService`) and is verified at startup via `provideAppInitializer` calling `GET /api/v1/users/me` with `withCredentials: true`.
- **Automatic Session Refresh & Invalidation:** `authInterceptor` attaches `withCredentials: true` on all requests, transparently refreshes expired tokens via `/api/v1/auth/refresh` (with in-flight deduplication), and clears the client session on unrecoverable `401` responses.
- **Defense in Depth on Execution:** Combines SSRF URL validation (`UrlSecurityValidator`), sandboxed GraalJS execution (`SandboxedScriptEngine`), and risk-based confirmation gates for AI-initiated actions.
- **Sovereign Bhagwa Design System:** Light (*Porcelain Pearl*) and Dark (*Obsidian*) themes built on calibrated saffron (`bhagwa-*`) and `gold-*` tokens with strict WCAG 2.1 AA contrast compliance ([agents/colorsGuide.md](agents/colorsGuide.md)).

---

## Getting Started

### Prerequisites

- **Java 21** (JDK 21)
- **Maven** (or use the included `./mvnw` wrapper)
- **PostgreSQL** (running locally or accessible over network)
- **Node.js & npm** (compatible with Angular CLI `22.2.5` and `npm@11`)
- *(Optional)* **Google Gemini API Key** for AI chat endpoints
- *(Optional)* **SMTP credentials** (e.g., Gmail App Password) for sending invitation and password-reset emails

### 1. Backend Setup (`backend/apiaura`)

1. Copy the environment template and configure your database, JWT secret, CORS origin, Gemini key, and admin defaults:
   ```bash
   cd backend/apiaura
   cp .env.example .env
   ```
   Key variables in `backend/apiaura/.env`:
   - `DB_CONNECTION=postgresql`, `DB_HOST`, `DB_PORT=5432`, `DB_DATABASE`, `DB_USERNAME`, `DB_PASSWORD`
   - `CORS_ALLOWED_ORIGINS=http://localhost:4200` (must match the frontend URL)
   - `JWT_SECRET` (at least 32 characters; also used to derive the AES-256 key for organization invitations)
   - `GEMINI_API_KEY` & `GEMINI_MODEL` (optional, for AI assistant endpoints)
   - `MAIL_*`, `MAIL_ENABLED`, `FRONTEND_URL=http://localhost:4200`
   - `ADMIN_EMAIL`, `ADMIN_PASSWORD`, `ADMIN_NAME`

2. **Seed initial RBAC permissions, roles, and Super Admin user** (opt-in via CLI flags; see [cli_commands/cli_commands.md](cli_commands/cli_commands.md)):
   ```bash
   # Seed once and exit cleanly
   ./mvnw spring-boot:run -Dspring-boot.run.arguments="--seed --exit"
   ```

3. **Start the backend server** (runs on `http://localhost:8080` by default):
   ```bash
   ./mvnw spring-boot:run
   ```

### 2. Frontend Setup (`frontend`)

1. Install dependencies and configure environment variables:
   ```bash
   cd frontend
   cp .env.example .env
   npm install
   ```
   `frontend/.env` configures `DEV_API_BASE_URL` (default `http://localhost:8080/api/v1`) and `PROD_API_BASE_URL`. Running `npm start`, `npm run build`, or `npm test` automatically runs `scripts/set-env.mjs` to generate `src/environments/environment*.ts`.

2. **Start the Angular dev server** (runs on `http://localhost:4200`):
   ```bash
   npm start
   ```

---

## API Overview & Postman Collection

All backend REST endpoints are prefixed with `/api/v1`:

| Domain | Base Endpoints |
| :--- | :--- |
| **Auth** | `/api/v1/auth/register`, `/login`, `/refresh`, `/logout`, `/logout-all`, `/forgot-password`, `/reset-password` |
| **Users & RBAC** | `/api/v1/users/**`, `/api/v1/roles/**`, `/api/v1/permissions/**` |
| **Organizations & Invites** | `/api/v1/organizations/**`, `/api/v1/organizations/{id}/invitations/**`, `/api/v1/organizations/invitations/{verify,accept,reject,accept-and-register}` |
| **Workspaces** | `/api/v1/workspaces/**`, `/api/v1/workspaces/{workspaceId}/members/**` |
| **Collections & Requests** | `/api/v1/workspaces/{id}/collections`, `/api/v1/collections/{id}/requests`, `/api/v1/requests/{id}/{headers,query-parameters,path-parameters}` |
| **Environments** | `/api/v1/workspaces/{id}/environments`, `/api/v1/environments/{id}/{activate,deactivate,variables}` |
| **Execution & History** | `POST /api/v1/requests/{requestId}/execute`, `/api/v1/history/**` |
| **Testing & Workflows** | `POST /api/v1/test-suites/{testSuiteId}/execute`, `/api/v1/workspaces/{id}/workflows`, `POST /api/v1/workflows/{id}/execute` |
| **AI Assistant** | `/api/v1/ai/workspaces/{id}/sessions`, `/api/v1/ai/sessions/{id}/{messages,actions}`, `/api/v1/ai/actions/{id}/{confirm,reject}` |
| **Audit & Health** | `/api/v1/workspaces/{id}/audit-logs`, `/api/v1/audit-logs/user/{userId}`, `/actuator/health` |

Import [postman/ApiAura_Auth_RBAC.postman_collection.json](postman/ApiAura_Auth_RBAC.postman_collection.json) into Postman to test authentication, RBAC management, and organization invitation flows with pre-configured test scripts that automatically capture `accessToken`, `refreshToken`, `userId`, `roleId`, `permissionId`, `organizationId`, and `invitationToken`.

---

## Testing & Build Verification

### Backend (`backend/apiaura`)
```bash
./mvnw test
```

### Frontend (`frontend`)
```bash
npm test -- --watch=false
npm run build
```

---

## Current Status & Roadmap

| Area | Status | Notes |
| :--- | :--- | :--- |
| **Backend: Auth, Users, Orgs, Invitations & RBAC** | Implemented | Full REST API, encrypted invites, 36 canonical permissions, CLI seeder |
| **Backend: Collections, Requests, Environments, Execution & History** | Implemented | SSRF validator, variable interpolation, GraalJS sandbox (`OAUTH2` & query API-key execution pending) |
| **Backend: Test Suites, Workflows & Audit Logs** | Implemented | 9 assertion types, multi-step variable chaining (workflow execution `RequestExecution` lookup needs repository injection) |
| **Backend: Gemini AI Assistant** | Implemented (Beta) | Sessions, chat, `create_api_request` & `execute_api_request`, risk classifier (`AiPermissionService` RBAC link & confirmed-action execution pending) |
| **Frontend: Shell, Auth Modal, Profile, Reset Password & Admin Console** | Implemented | Angular 22 Signals, HttpOnly cookie auth, Bhagwa light/dark theme, User/Role/Permission/Org governance UI |
| **Frontend: API Studio (`/apis`, `/environments`, `/workflows`, `/invite/accept`, AI UI)** | Planned | Backend endpoints exist; frontend routes & components are next to be built |

---

## Additional Documentation

- [AGENTS.md](AGENTS.md) — Workspace directives, cookie-auth invariants, and verification commands
- [agents/authFlow.md](agents/authFlow.md) — Authentication sequence diagram and Angular Signal state rules
- [agents/colorsGuide.md](agents/colorsGuide.md) — Bhagwa color palette, WCAG contrast matrix, and CSS tokens
- [agents/topbarNavBarSidebar.md](agents/topbarNavBarSidebar.md) — Tri-level layout shell specification
- [cli_commands/cli_commands.md](cli_commands/cli_commands.md) — Backend CLI database seeding options and examples
- [diagrams/er.md](diagrams/er.md) — Mermaid ER diagram of the domain data model
- [frontend/README.md](frontend/README.md) — Angular CLI reference
