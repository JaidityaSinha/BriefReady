# BriefReady Application API

Spring Boot is the application API and source of truth. AI analysis output is validated before it is persisted. The FastAPI contract remains documented separately in `api-contract.md`.

## Authentication

| Method | Route | Behavior |
|---|---|---|
| POST | `/api/v1/auth/register` | Open registration; normalizes email, hashes the password with BCrypt, and returns a short-lived bearer token |
| POST | `/api/v1/auth/login` | Verifies email and password and returns a new bearer token |
| POST | `/api/v1/auth/logout` | Revokes the current token's persisted session; requires a bearer token |
| GET | `/api/v1/auth/me` | Returns the current authenticated account; requires a bearer token |

Registration body:

```json
{
  "email": "person@example.com",
  "password": "a-long-password-at-least-12-chars",
  "displayName": "Person"
}
```

Login body:

```json
{
  "email": "person@example.com",
  "password": "a-long-password-at-least-12-chars"
}
```

Successful registration and login return `accessToken`, `tokenType`, `expiresAt`, and a user identity object. Send the token in `Authorization: Bearer <accessToken>`. Passwords must contain 12–128 characters and fit within BCrypt's 72-byte UTF-8 input limit. Tokens expire after 30 minutes by default (`JWT_TTL` accepts a Spring duration such as `PT30M`). Logout revokes the persisted session immediately. `JWT_SECRET` must be base64-encoded random bytes with at least 32 decoded bytes; generate one with `openssl rand -base64 32` and provide it through deployment secrets.

For local/manual sign-in, the repository [README](../README.md) lists the optional demo account. Register it in the environment being tested if it does not already exist; it is not a production credential.

All application routes require a bearer token except registration, login, and CORS preflight requests. Every project read and mutation checks current active membership and permissions on the backend. Project lists and dashboard results include only projects where the account is an active member. Accounts without membership receive `404` for project resources so project IDs do not reveal project existence. Project members work with the same persisted project and shared history; changing a role or deactivating membership takes effect on subsequent requests.

Project permissions:

| Action | Owner | Project Manager | Developer | Viewer |
|---|---:|---:|---:|---:|
| Read project, evidence, graph, and history | Yes | Yes | Yes | Yes |
| Create requirements | Yes | Yes | Yes | No |
| Edit or propose a requirement change | Yes | Yes | Yes | No |
| Approve/reject requirements and resolve clarifications | Yes | Yes | No | No |
| Answer clarifications and record decisions | Yes | Yes | Yes | No |
| Analyze/review Scope Drift proposals | Yes | Yes | No | No |
| Delete project or requirements | Yes | No | No | No |

Developer edits to an approved requirement use the existing update path: the approved snapshot is preserved and the edited requirement returns to `PENDING` for manager review. New projects created by `POST /api/v1/analysis` assign the authenticated creator as Owner in the same persistence transaction.

Projects created before account support have no creator attribution. To map those legacy projects, set `LEGACY_PROJECT_OWNER_EMAIL` to an existing registered account email; startup assigns only projects with no active membership to that account. Without this setting, legacy projects remain stored but inaccessible until an operator maps them. See [Team and access](#team-and-access) for current membership and invitation routes.

## Analysis

`POST /api/v1/analysis`

```json
{
  "projectRequest": "Build a modern website..."
}
```

Returns the persisted project identifier with the original analysis:

```json
{
  "projectId": "uuid",
  "analysis": {}
}
```

## Project and brief retrieval

| Method | Route | Response |
|---|---|---|
| GET | `/api/v1/projects/{projectId}` | Project details |
| GET | `/api/v1/projects/{projectId}/requirements` | Requirements and approval state |
| GET | `/api/v1/projects/{projectId}/evidence` | Exact evidence text and source offsets |
| GET | `/api/v1/projects/{projectId}/clarifications` | Questions, answers, context, and status |
| GET | `/api/v1/projects/{projectId}/graph` | Persisted graph nodes and validated edges |
| GET | `/api/v1/projects/{projectId}/versions` | Version summaries, newest first |
| GET | `/api/v1/projects/{projectId}/versions/{versionNumber}` | Historical snapshot JSON |
| GET | `/api/v1/projects` | Projects ordered by most recently updated |
| GET | `/api/v1/projects/dashboard` | Recent projects with persisted requirement, approval, clarification, and scope-review counts |

Graph node types are `SOURCE`, `REQUIREMENT`, `EVIDENCE`, `CLARIFICATION`, and `DECISION`. Each edge includes its relation type and optional reason. Evidence-to-source links are persisted from each evidence record's project and exact source offsets; older evidence records without an explicit edge are linked from their persisted project association. Decisions are linked to the clarification they address; AI-suggested edges are validated and stored separately.

## Requirement edits and approvals

| Method | Route | Behavior |
|---|---|---|
| POST | `/api/v1/projects/{projectId}/requirements` | Add a requirement as `INFERRED` and `PENDING` |
| PUT | `/api/v1/projects/{projectId}/requirements/{requirementId}` | Update title/description only if `expectedVersionNumber` is current; reset approval to `PENDING` |
| POST | `/api/v1/projects/{projectId}/requirements/{requirementId}/approve` | Approve a requirement |
| POST | `/api/v1/projects/{projectId}/requirements/{requirementId}/reject` | Reject a requirement |
| DELETE | `/api/v1/projects/{projectId}/requirements/{requirementId}` | Delete requirement and its evidence/edges |

Create requirement body:

```json
{
  "title": "User authentication",
  "description": "Users can log in."
}
```

Requirement updates also include `expectedVersionNumber` from the newest brief
version the editor loaded (use `0` when the project has no versions). A stale
version returns `409` without applying the update.

Deleting a requirement removes its evidence and graph edges. Related clarifications and decisions are retained; the clarification is detached from the deleted requirement.

## Clarifications and decisions

| Method | Route | Behavior |
|---|---|---|
| PUT | `/api/v1/projects/{projectId}/clarifications/{clarificationId}/answer` | Store an answer and mark it `ANSWERED` |
| POST | `/api/v1/projects/{projectId}/clarifications/{clarificationId}/resolve` | Resolve an answered clarification |
| POST | `/api/v1/projects/{projectId}/clarifications/{clarificationId}/decisions` | Record a decision for an answered clarification |

Answer body:

```json
{
  "answer": "Use the client's existing provider.",
  "expectedVersionNumber": 4
}
```

Clarification answers use the same current-version check and return `409` if
another member changed the project since the editor loaded it.

Decision body:

```json
{
  "decisionText": "Use the existing provider."
}
```

New decisions begin with approval status `PENDING`; answering a question does not create an artificial decision.

## Scope Drift

| Method | Route | Behavior |
|---|---|---|
| POST | `/api/v1/projects/{projectId}/scope-drift/analyze` | Compare a new client request with the approved requirements and persist AI findings as pending scope changes |
| GET | `/api/v1/projects/{projectId}/scope-drift/changes` | List findings, newest first |
| POST | `/api/v1/projects/{projectId}/scope-drift/changes/{changeId}/accept` | Record human acceptance of a proposed change |
| POST | `/api/v1/projects/{projectId}/scope-drift/changes/{changeId}/reject` | Record human rejection of a proposed change |
| PUT | `/api/v1/projects/{projectId}/scope-drift/changes/{changeId}/classification` | Owner or Project Manager resolves an uncertain classification and selects accepted requirement IDs |

Analysis body:

```json
{
  "newClientRequest": "Add an admin dashboard with analytics."
}
```

Scope Drift compares requests with the current accepted active requirement content, including the previous approved content while a draft is pending. Returned requirement IDs and evidence are validated before persistence. Resolving a classification does not edit the brief. Analysis, classification, and rejection do not increment the version; a proposed change advances the minor component only when its approved content is actually incorporated into the brief.

## Versioning and errors

Brief versions are persisted and displayed as `X.Y.Z`; the monotonically increasing `versionNumber` remains the API identifier for a history entry. Each version retains an immutable snapshot and change summary. The semantic components advance as follows:

| Committed change | Version change | Example |
|---|---|---|
| Project Brief content or ordinary requirement/clarification/decision change | Increment major; reset minor and patch to zero | `1.2.3` → `2.0.0` |
| Approved Scope Drift change incorporated into the brief | Increment minor; reset patch to zero | `2.0.0` → `2.1.0` |
| Saved adversarial decision or human response | Increment patch and add a history entry | `2.1.0` → `2.1.1` |

Merely analyzing or rejecting a Scope Drift proposal does not create a minor version. Adversarial accept/reject decisions and human responses appear in project history as separate patch entries; a human-approved resolution that changes the brief is also persisted as an adversarial patch. Existing two-part version records retain their historical snapshots and are represented with a zero patch component (`X.Y.0`). Project row locking serializes version allocation. Requirement edits and clarification answers include the latest brief version as a concurrency precondition; stale writes return `409`. No-op edits do not create a new brief version. Invalid request bodies return `400`; missing projects/resources return `404`; invalid workflow transitions return `409`.

Project deletion archives the project, disables its memberships, revokes pending
invitations and ownership transfers, and retains linked project records and
audit history. Archived projects are excluded from active project listings and
all protected project APIs.

## Adversarial analysis runs

| Method | Path | Purpose |
| --- | --- | --- |
| POST | `/api/v1/projects/{projectId}/adversarial/runs` | Start an asynchronous analysis and receive a `PENDING` run |
| GET | `/api/v1/projects/{projectId}/adversarial/runs` | List historical run status and hashes |
| GET | `/api/v1/projects/{projectId}/adversarial/runs/{runId}` | Poll status and read its immutable snapshot and persisted findings |
| POST | `/api/v1/projects/{projectId}/adversarial/runs/{runId}/analysts/{analyst}/retry` | Retry only the named failed analyst |
| POST | `/api/v1/projects/{projectId}/adversarial/runs/{runId}/findings/{findingId}/review` | Record a human review, resolution, or severity and likelihood override |
| POST | `/api/v1/projects/{projectId}/adversarial/runs/{runId}/resolutions` | Save changed human-approved resolutions as a versioned adversarial patch |
| GET | `/api/v1/projects/{projectId}/adversarial/runs/{runId}/findings/{findingId}/review-history` | Read append-only human review events |
| GET | `/api/v1/projects/{projectId}/adversarial/runs/{runId}/graph` | Read nodes and edges for this historical run's Adversarial Graph |

Only one `PENDING` or `RUNNING` analysis can exist per project. Each run stores
its context snapshot, SHA-256 content hash, brief version reference, original
AI finding output, and normalized findings. No project change automatically
starts a run.

The backend permits browser requests from `http://localhost:5173` by default. Set `FRONTEND_ORIGIN` to the deployed frontend origin. The frontend API base URL is configurable with `VITE_API_BASE_URL` and defaults to `http://localhost:8080/api/v1`.

## Team and access

All project team routes require a bearer token. Project membership and role checks
are enforced by the backend on every request. The API role values are `OWNER`,
`PROJECT_MANAGER`, `DEVELOPER`, and `VIEWER`. Owners and Project Managers can
create, resend, and revoke invitations; Project Managers may invite Developers
and Viewers only. Every authenticated user can read invitations addressed to
their account email and accept or reject them. An invitation can be accepted
after registration as long as the authenticated account email matches the
invited address.

| Method | Path | Purpose |
| --- | --- | --- |
| GET | `/api/v1/projects/{projectId}/team/members` | List active members and roles |
| PUT | `/api/v1/projects/{projectId}/team/members/{userId}/role` | Change a non-Owner member role |
| DELETE | `/api/v1/projects/{projectId}/team/members/{userId}` | Remove a member while retaining history |
| POST | `/api/v1/projects/{projectId}/team/leave` | Leave a project (an Owner must transfer first) |
| POST | `/api/v1/projects/{projectId}/team/invitations` | Invite by email with `{ "email": "...", "role": "DEVELOPER" }` |
| GET | `/api/v1/projects/{projectId}/team/invitations` | List invitation state (never returns tokens) |
| POST | `/api/v1/projects/{projectId}/team/invitations/{invitationId}/revoke` | Revoke a pending invitation |
| POST | `/api/v1/projects/{projectId}/team/invitations/{invitationId}/resend` | Resend an invitation and replace its token/expiry |
| GET | `/api/v1/team/invitations/received` | List invitations addressed to the signed-in email |
| POST | `/api/v1/team/invitations/{invitationId}/accept` | Accept an inbox invitation as the invited email |
| POST | `/api/v1/team/invitations/{invitationId}/reject` | Reject an inbox invitation as the invited email |
| POST | `/api/v1/team/invitations/accept` | Accept with `{ "token": "..." }` while signed in as the invited email |
| POST | `/api/v1/projects/{projectId}/team/ownership-transfers` | Propose transfer with `{ "userId": "..." }` |
| POST | `/api/v1/team/ownership-transfers/accept` | Recipient accepts with `{ "token": "..." }` |
| POST | `/api/v1/projects/{projectId}/team/ownership-transfers/{transferId}/revoke` | Revoke a pending transfer |
| GET | `/api/v1/projects/{projectId}/team/audit` | Read team lifecycle audit history |

Invitation emails contain a one-time `acceptanceUrl`. The raw random invitation
token is not returned in API responses or persisted; only its SHA-256 hash is
stored. Tokens are single-use
and expire after seven days. Email send failure returns `503 Service Unavailable`
and rolls back the invitation. Expired and revoked invitations cannot be
accepted; invitation states are `PENDING`, `ACCEPTED`, `REJECTED`, `EXPIRED`,
and `REVOKED`. Inbox actions verify the authenticated account email and
acceptance creates membership with the exact invited role in the same transaction.

Configure the API with `SMTP_HOST`, `SMTP_PORT`, `SMTP_USERNAME`, `SMTP_PASSWORD`,
`SMTP_AUTH`, `SMTP_STARTTLS`, `SMTP_SSL`, `SMTP_CONNECTION_TIMEOUT`,
`SMTP_TIMEOUT`, `SMTP_WRITE_TIMEOUT`, and `INVITATION_FROM_EMAIL`. Set these as
Railway backend-service variables using credentials and a verified sender from
your SMTP provider; never put SMTP credentials in frontend variables.

Owners can invite Project Managers, Developers, and Viewers. Project Managers
can invite and manage Developers and Viewers only. Only an Owner can initiate a
transfer, and the recipient must already be an active member. Acceptance makes
the former Owner a Project Manager. Removal and leaving deactivate membership
immediately while preserving audit and project contribution records.
