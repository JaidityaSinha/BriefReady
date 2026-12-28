<p align="left">   <img src="https://img.shields.io/badge/Java-25-orange?logo=openjdk" alt="Java 25"/>   <img src="https://img.shields.io/badge/Spring%20Boot-4-brightgreen?logo=springboot" alt="Spring Boot"/>   <img src="https://img.shields.io/badge/FastAPI-Python-009688?logo=fastapi" alt="FastAPI"/>   <img src="https://img.shields.io/badge/React-19-61DAFB?logo=react" alt="React"/>   <img src="https://img.shields.io/badge/TypeScript-5-3178C6?logo=typescript" alt="TypeScript"/>   <img src="https://img.shields.io/badge/PostgreSQL-Database-4169E1?logo=postgresql" alt="PostgreSQL"/> </p>

<img width="1851" height="927" alt="Screenshot 2026-12-28 171340" src="https://github.com/user-attachments/assets/8b4dff5d-9936-411e-bf59-fbf89d85aa47" />



# BriefReady

### Clarity Before Commitment.

Turn informal client requests into structured,
evidence-backed project briefs.

[Live Demo: www.briefready.in](https://www.briefready.in)

<img width="1837" height="927" alt="Screenshot 2026-12-28 171643" src="https://github.com/user-attachments/assets/c18a82f3-a9e6-4882-9090-83a788403cc5" />

## The Product

<img width="1878" height="1118" alt="briefready_readme_2x2" src="https://github.com/user-attachments/assets/6d901510-0bb4-4b67-b95a-f998b2e3fbe1" />


## What it does

- Analyze a client request and organize extracted requirements by classification and approval status.
- Keep source evidence attached to requirements so reviewers can see where each item came from.
- Edit, approve, reject, and remove requirements, and answer clarification questions.
- Compare later client requests with approved requirements to identify additions, conflicts, and removals.
- Review scope proposals; accepted changes enter the brief’s review flow, while rejected proposals remain recorded.
- Explore requirement provenance and browse the shared brief's `X.Y.Z` version history.
- Run adversarial checks, review findings, and trace human decisions and responses alongside the brief history.
- Invite teammates and manage project access through role-based membership; accepted invitations join the same shared project.

The AI service proposes structured findings. The Spring Boot API validates and persists application data in PostgreSQL and remains the source of truth for saved status and history.

## Application pages

| Path | Purpose |
|---|---|
| `/login` | Create an account or sign in |
| `/` | Project overview and dashboard |
| `/brief` | Requirements, evidence, decisions, and clarifications |
| `/scope-drift` | Analyze new requests and review proposed scope changes |
| `/graph` | Explore the project provenance graph |
| `/adversarial-testing` | Run analyst checks and review findings |
| `/adversarial-graph` | Explore the source, findings, and review history |
| `/history` | Review saved brief versions and changes |
| `/team` | Manage project members and invitations, and respond to invitations for your account |
| `/invite`, `/ownership` | Accept a team invitation or ownership transfer |

### Adversarial reviews

Analyst completion is based on whether the analysis ran successfully, not on how many findings it returned. Reviewers can accept or reject a finding with an explanation, or mark it addressed when a real brief change resolves it. Review decisions and human responses are recorded in project history as adversarial activity patches.

### Brief versioning and history

Brief versions use three components (`X.Y.Z`): committed Project Brief changes advance the major component and reset minor and patch to zero; approved Scope Drift changes advance the minor component and reset patch to zero; adversarial review decisions and human responses are recorded as history patches and advance the patch component. History entries retain the actor, action, and associated brief version so project members can follow the shared change timeline.

### Authentication and project access

Create an account or sign in at `/login`. Application pages require an authenticated account, and project data is available only to active project members. Member roles determine which project actions are allowed.

For local/manual testing, use this demo account:

| Field | Value |
|---|---|
| Email | `demo123@gmail.com` |
| Password | `demo12345678` |

The application does not create this account automatically. Register it from `/login` (for example, with the display name `Demo User`) in the environment you are testing if it does not already exist. Do not rely on this demo password for production or expose it as a production credential.

## Architecture

| Service | Technology | Local port |
|---|---|---:|
| Web frontend | React 19, TypeScript, Vite | 5173 (Vite) or 3000 (Docker) |
| Application API | Java 25, Spring Boot, Spring Data JPA | 8080 |
| AI service | Python, FastAPI | 8000 (manual) or 8001 (Docker internal) |
| Database | PostgreSQL | 5432 |

The frontend calls the Spring API under `/api/v1`. The API calls the AI service for analysis and stores projects, requirements, evidence, scope changes, decisions, and brief versions in PostgreSQL. The AI service uses Groq for request analysis.

See [`docs/application-api.md`](docs/application-api.md) for application routes and [`docs/api-contract.md`](docs/api-contract.md) for the AI analysis contract.

## Run locally with Docker Compose

Requirements: Docker with Compose.

1. Copy `.env.example` to `.env` and set a strong database password and a valid Groq API key:

   ```powershell
   Copy-Item .env.example .env
   ```

2. Start the services:

   ```powershell
   docker compose up --build
   ```

3. Open [http://localhost:3000](http://localhost:3000).

Compose starts PostgreSQL, the AI service, the API, a one-shot migration service, and the frontend. PostgreSQL is only exposed inside the Compose network. The migration service applies the SQL files in `backend/src/main/resources/db/migration` after the API initializes the base schema.

## Run services manually

Requirements: Java 25, Node.js/npm, Python 3, and PostgreSQL. Create a database named `briefready` and configure its credentials.

### AI service

From `ai-service`:

```powershell
py -m venv .venv
.\.venv\Scripts\Activate.ps1
pip install -r requirements.txt
$env:GROQ_API_KEY = "your-groq-api-key"
uvicorn main:app --reload --port 8000
```

### Application API

From `backend`:

```powershell
$env:DB_URL = "jdbc:postgresql://localhost:5432/briefready"
$env:DB_USERNAME = "postgres"
$env:DB_PASSWORD = "your-local-database-password"
$env:AI_SERVICE_URL = "http://localhost:8000"
$env:JWT_SECRET = (openssl rand -base64 32)
.\mvnw.cmd spring-boot:run
```

Hibernate schema update is the local default. Production deployments should apply the checked-in SQL migrations and use `DDL_AUTO=validate`.

### Frontend

From `frontend`:

```powershell
npm ci
$env:VITE_API_BASE_URL = "http://localhost:8080/api/v1"
npm run dev
```

Open [http://localhost:5173](http://localhost:5173).

## Configuration

| Variable | Used by | Description |
|---|---|---|
| `DB_NAME` | Compose | PostgreSQL database name; defaults to `briefready` |
| `DB_USERNAME` | API, Compose | PostgreSQL user |
| `DB_PASSWORD` | API, Compose | PostgreSQL password; keep secret |
| `DB_URL` | API | JDBC URL, such as `jdbc:postgresql://localhost:5432/briefready` |
| `GROQ_API_KEY` | AI service | API key required for live AI analysis |
| `JWT_SECRET` | API | Base64-encoded random secret of at least 32 bytes for signing access tokens; generate with `openssl rand -base64 32` |
| `JWT_TTL` | API | Access token lifetime as a duration; defaults to `PT30M` |
| `LEGACY_PROJECT_OWNER_EMAIL` | API | Optional existing account email to assign ownership of projects created before authentication |
| `AI_SERVICE_URL` | API | Base URL of the AI service |
| `FRONTEND_ORIGIN` | API | Allowed frontend origin for browser requests |
| `SMTP_HOST` | API | SMTP server hostname used to deliver project invitations |
| `SMTP_PORT` | API | SMTP port; defaults to `587` |
| `SMTP_USERNAME` | API | SMTP account username, when required by the provider |
| `SMTP_PASSWORD` | API | SMTP account password or provider app password; keep secret |
| `SMTP_AUTH` | API | Whether SMTP authentication is enabled; defaults to `true` |
| `SMTP_STARTTLS` | API | Enable STARTTLS; defaults to `true` |
| `SMTP_SSL` | API | Enable implicit TLS (typically for port `465`); defaults to `false` |
| `SMTP_CONNECTION_TIMEOUT` | API | SMTP connection timeout in milliseconds; defaults to `5000` |
| `SMTP_TIMEOUT` | API | SMTP response timeout in milliseconds; defaults to `5000` |
| `SMTP_WRITE_TIMEOUT` | API | SMTP write timeout in milliseconds; defaults to `5000` |
| `INVITATION_FROM_EMAIL` | API | Verified sender address for BriefReady invitation emails |
| `VITE_API_BASE_URL` | Frontend build/dev | API base URL, including `/api/v1`; defaults to local port 8080 |
| `DDL_AUTO` | API | Hibernate schema behavior; local default is `update` |
| `SHOW_SQL` | API | Enable Hibernate SQL logging; defaults to `false` |
| `PORT` | API | HTTP listening port; defaults to `8080` |

`.env.example` contains the variables needed by Compose. Do not commit real credentials or API keys.

## Deployment notes

The public frontend is [www.briefready.in](https://www.briefready.in). The repository does not define the live hosting provider or public API hostname; deployment-specific API URL and CORS settings must match the configured hosting environment.

For a production deployment:

- Keep PostgreSQL private and use managed backups.
- Configure secrets through the hosting platform rather than committing them.
- Point the frontend build’s `VITE_API_BASE_URL` to the public API base URL ending in `/api/v1`.
- Set `FRONTEND_ORIGIN` to the deployed frontend origin and enable SPA fallback to `index.html` for the routes above.
- Apply all SQL migration scripts under `backend/src/main/resources/db/migration` in version order (V1–V13), then set `DDL_AUTO=validate`.
- On Railway, configure the SMTP variables above on the Spring Boot backend service with values from your mail provider. At minimum, set `SMTP_HOST`, `SMTP_PORT`, `SMTP_USERNAME`, `SMTP_PASSWORD`, and `INVITATION_FROM_EMAIL`; use provider-required values for `SMTP_AUTH`, `SMTP_STARTTLS`, and `SMTP_SSL`. Invitation creation returns an error and rolls back if SMTP delivery is unavailable.
- Use a Java 25 runtime for the Spring API.

**Access note:** The application requires sign-in and checks project membership and roles. Keep JWT, database, and AI-service credentials secret, and use HTTPS for deployed environments. CORS is not a substitute for authentication.

## Repository map

```text
BriefReady/
├── ai-service/                         FastAPI AI analysis service
│   ├── api/                             Analysis and scope-drift endpoints
│   ├── benchmarks/                      Analysis benchmark scripts
│   ├── models/                           AI request/response schemas
│   ├── services/                         Analysis and Groq integration
│   ├── tests/                            AI service tests
│   ├── main.py                           FastAPI application entry point
│   └── requirements.txt                  Python dependencies
├── backend/                             Spring Boot application API
│   ├── src/main/java/com/briefready/backend/ Java application source
│   │   ├── config/                       Application and security configuration
│   │   ├── controller/                   HTTP API controllers
│   │   ├── dto/
│   │   │   ├── request/                   Incoming API data types
│   │   │   └── response/                  Outgoing API data types
│   │   ├── entity/                       Persisted domain models
│   │   ├── exception/                    Error handling
│   │   ├── repository/                   Database access
│   │   └── service/                      Application and business logic
│   ├── src/main/resources/
│   │   └── db/migration/                 Versioned SQL migrations
│   ├── src/test/java/com/briefready/backend/ Backend tests
│   └── pom.xml                           Maven build and dependencies
├── docs/                                 API and architecture documentation
│   ├── application-api.md                Application API reference
│   └── api-contract.md                   AI service contract
├── frontend/                             React and TypeScript web application
│   ├── public/                           Static assets
│   ├── src/
│   │   ├── components/
│   │   │   ├── layout/                    App shell and navigation
│   │   │   └── ui/                        Reusable interface components
│   │   ├── contexts/                     React context providers
│   │   ├── hooks/                        Reusable React hooks
│   │   ├── pages/                        Route-level screens
│   │   ├── services/                     API clients
│   │   ├── types/                        Shared TypeScript types
│   │   └── utils/                        Shared frontend utilities
│   └── package.json                      Frontend scripts and dependencies
├── compose.yaml                          Local multi-service deployment
├── qodana.yaml                           Qodana code-quality configuration
└── README.md                             Setup, usage, and project overview
```

## Developer commands

Run these from the relevant directory:

```powershell
# Frontend
npm run lint
npm run build

# Backend
.\mvnw.cmd test
```

### Icon Attribution

Animal avatar icons used in BriefReady are provided by **Magnific AI, S.L.U.**, registered in the Commercial Registry of Málaga, Volume 4994, Sheet 217, Page MA-113059, Tax Number B-93183366, with registered office at 13 Molina Lario Street, 5th Floor, 29015 Málaga, Spain.
