# Round 3 Architecture Audit and Compatibility Plan

**Milestone:** 1 — architecture audit, implementation plan, and database/API compatibility review
**Audited:** 2026-12-27

> This is a point-in-time audit of the repository as it existed on the date above. Its compatibility findings and proposed milestones are historical, not descriptions of the current application. For current behavior and API routes, see the [repository README](../README.md) and [application API guide](application-api.md).

## Current architecture

- `frontend/` is a React 19, TypeScript, Vite single-page application. `App.tsx` routes overview, brief, brief history, provenance graph, and scope drift pages under `AppLayout`. `projectApi.ts` is the shared Axios API boundary. The provenance graph is its own React Flow page and renders persisted nodes and relations.
- `backend/` is a Spring Boot 4.2 application. Controllers delegate to services; repositories persist the project aggregate. `AnalysisService` validates AI output before `AnalysisPersistenceService` persists it. Requirement mutations, clarifications, decisions, scope changes, graph relations, and brief versions already have dedicated services and DTOs.
- PostgreSQL is the persistence source of truth. Existing entities are `Project`, `Requirement`, `Evidence`, `Clarification`, `Decision`, `RequirementRelation`, `ScopeChange`, and `BriefVersion`. Project-scoped resources already use UUIDs and enforce project/resource pairing in service methods.
- Brief snapshots are serialized JSON stored as `TEXT` in `brief_versions`. `BriefVersioningService` locks the project row before allocating a version number and writing a snapshot. `ProjectRepository.findByIdForUpdate` is also available for serializing project mutations.
- `ai-service/` is FastAPI with Groq integration. The existing requirement and scope-drift contracts use typed Pydantic response models. Milestone 0 added an adversarial AI endpoint, but Spring Boot does not yet call it and there is no persistence or run orchestration for it.
- Compose runs Postgres, FastAPI, Spring Boot, a one-shot migration container, and the frontend. `frontend/nginx.conf` proxies `/api/` to a Railway private hostname. No Railway configuration file is present in this checkout.

## Compatibility findings

### Authentication and project access

- There is no Spring Security dependency, user entity, authentication endpoint, request principal, or project membership model. Current project APIs are unauthenticated, so authorization must be introduced at the backend before team-facing UI controls are meaningful.
- `Project` has no creator/user reference. Existing project rows therefore have no reliable ownership attribution. A database migration cannot infer which account should own them. The migration needs an explicit legacy-project policy before access is restricted; future projects can assign the creating authenticated user as Owner atomically.
- Project-specific authorization should resolve membership from PostgreSQL on each request (or through a short-lived, safely invalidated authorization lookup), rather than treating JWT role claims as authoritative. Existing service checks can be extended with project authorization at the service boundary while controllers keep their current routes.
- New invitation tokens fit a separate invitation entity/table with a unique token hash, normalized invited email, role/state/expiry, and accepted/revoked timestamps. Membership history and audit records should be retained when access ends; avoid deleting contribution entities or using cascading removal for membership lifecycle.

### Scope Drift

- Existing Scope Drift compares against active approved requirements and includes resolved clarifications and approved decisions. Its persistence and human review paths are established and should remain the write path.
- The current persisted `ScopeChangeType` enum and FastAPI schema have `NEW`, `MODIFIED`, `CONFLICTING`, and `REMOVED`; neither includes `NEEDS_CLARIFICATION`. `ScopeChange` stores affected requirement IDs as text, and proposals already retain source request text, reasoning, evidence, review state, and resulting requirement linkage.
- Matching improvements can be introduced behind the existing AI client request/response and `ScopeDriftIntegrityService`/`ScopeChangePersistenceService` boundary. Adding `NEEDS_CLARIFICATION` requires coordinated Pydantic, Java enum/DTO, database compatibility, API docs, and workflow changes. It should not bypass existing proposal acceptance/rejection or brief versioning.
- Splits and merges can use new requirement identities plus `RequirementRelation` (`DERIVED_FROM`/`SUPERSEDES`) and immutable snapshots. Approved requirement rows should be deactivated/superseded rather than physically removed for this workflow.

### Adversarial testing

- The Milestone 0 FastAPI endpoint accepts a brief object and returns findings. It has no Java caller, project authorization, context snapshot, persistence, analyst execution records, or retry contract. Its current prompt runs all four perspectives in one model request; independent parallel analyst execution remains future work.
- Existing project retrieval and versioning services can construct the analysis context. Snapshots should be immutable records associated with a project and brief version, with content hash and stored source data; findings should refer to existing requirement/evidence/clarification/decision/scope records instead of copying source evidence as new authoritative records.
- New adversarial API contracts should be added to `AiServiceClient` only for Spring-to-FastAPI AI calls. Run creation, authorization, status, retries, correlations, review, and resolution belong to Spring Boot.

### Database and deployment

- V1 and V2 are plain PostgreSQL SQL scripts. Compose runs them in order after Spring Boot creates a base schema. The project has no Flyway or Liquibase dependency, and `spring.jpa.hibernate.ddl-auto` defaults to `update`; the scripts themselves are idempotent in several places but have no migration ledger.
- This means new schema work must include a new SQL migration and an explicit Compose invocation. Entity changes alone are insufficient for deployment. A safer deployment flow must ensure migration application is ordered before application code depends on the new columns/tables; currently the migration container waits for Hibernate and runs after the backend has started.
- Production documentation says to apply checked-in SQL and use `DDL_AUTO=validate`, but Compose currently uses `DDL_AUTO=update`. There is no tracked Railway config to verify how deployed migrations are run. This is a deployment compatibility gap to resolve when a schema-changing milestone is implemented.
- Existing migrations store brief history as text JSON, not PostgreSQL JSONB. New snapshot storage can follow the existing serialized snapshot convention for portability, or introduce JSONB with an explicit migration and tested mapping. Avoid rewriting historical brief snapshots.

## Proposed milestone implementation plan

The requested milestone order remains technically workable. No sequence change is proposed.

| Milestone | Implementation boundary and compatibility approach |
| --- | --- |
| 2 — Authentication | Add persistent users, BCrypt password hashing, registration/login/logout, and short-lived JWT access tokens. Keep project membership out of token authority. Add auth API DTOs and tests without changing project ownership yet. |
| 3 — RBAC | Add membership and role persistence, backend permission checks, and owner assignment for newly created projects. Preserve existing project/requirement/brief services and histories. Add a minimal login/registration gate and bearer-token plumbing now because backend enforcement would otherwise lock the existing frontend out; leave the visual authentication redesign for Milestone 15. |
| 4 — Invitations/lifecycle | Add hashed single-use expiring invitation tokens, acceptance, removal/leave, ownership transfer, and append-only project audit events. Use database transactions and locking for one-owner invariants. |
| 5 — Scope matching | Improve candidate matching/classification in the existing AI and integrity pipeline; use only accepted active brief content as baseline. Add matching fixtures and preserve the proposal persistence flow. |
| 6 — Scope clarification/versioning | Add `NEEDS_CLARIFICATION` through FastAPI, Java, schema/migration, and frontend/API contract boundaries. Record original AI result separately from human resolution; block approval until resolved; add benchmark and regression tests. |
| 7 — Adversarial integration | Extend the reviewed Milestone 0 code through existing FastAPI and `AiServiceClient` conventions. Do not introduce a competing analysis implementation. |
| 8 — Run persistence/orchestration | Add Spring-owned immutable context snapshots, run state, and one-active-run-per-project enforcement, with SQL migration and polling endpoints. |
| 9 — Analyst execution | Split the AI service into four independent analyst requests and add parallel orchestration, per-analyst state, partial failure, retry, and retained outputs. |
| 10 — Correlation/review/provenance | Persist analyst attributions, correlation decisions, findings, evidence links, review history, and human resolutions. Reuse existing provenance records and authorization checks. |
| 11 — Adversarial Graph | Add a separate full-page React Flow route and graph DTOs, keeping the existing provenance graph intact. |
| 12 — Versioning/staleness | Add immutable finding-resolution patches and significant-change stale tracking. Integrate project locking/version allocation with the existing brief version service. |
| 13 — Team & Access | Add the dedicated team screen and avatar stack, wired to authenticated membership APIs. |
| 14 — Navigation/top bar | Rework `AppLayout` and routes to the specified Intelligence menu and responsive hover/tap/keyboard behavior. |
| 15 — Auth visuals | Redesign the functional auth gate as split-screen login/registration pages using existing logo assets and tab-scoped first-open animation state. |
| 16 — Quality/deployment | Validate regression coverage, migrations from a clean and existing schema, Compose startup, frontend responsiveness, and deployment instructions/configuration. |

## Working tree and baseline validation

- At audit start, the branch was `main` with one local commit and two commits behind `origin/main`. By final inspection, local `main` and `origin/main` both point to `fafb903` (a merge commit containing the Milestone 0 integration and the two remote commits). The audit did not perform a Git merge or commit. `.idea/doNotAskNotifications.xml` also became modified during the session; it is unrelated and was preserved untouched.
- Backend tests: `backend/mvnw.cmd '-Dai.service.base-url=http://localhost:8001' -B test` — 47 tests passed. Running without that property fails because the existing test application context cannot resolve `AI_SERVICE_URL`.
- Frontend build: `npm run build` — passed. Vite reports a warning that a dependency's `use no memo` directive may not be preserved.
- AI service: `.venv\\Scripts\\python -m unittest discover -s tests -v` — 9 tests passed.
- Docker Compose: `docker compose config --quiet` — passed.

## Open item before RBAC implementation

Existing project records contain no creator identity. Before Milestone 3 restricts project access, choose how existing projects are assigned: a configured bootstrap account owns them, or an explicit administrative claim/mapping step assigns each project. Automatically granting the first registrant ownership would let an arbitrary user claim existing projects and is not a safe default.
