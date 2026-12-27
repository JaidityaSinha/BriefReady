<p align="left">   <img src="https://img.shields.io/badge/Java-25-orange?logo=openjdk" alt="Java 25"/>   <img src="https://img.shields.io/badge/Spring%20Boot-4-brightgreen?logo=springboot" alt="Spring Boot"/>   <img src="https://img.shields.io/badge/FastAPI-Python-009688?logo=fastapi" alt="FastAPI"/>   <img src="https://img.shields.io/badge/React-19-61DAFB?logo=react" alt="React"/>   <img src="https://img.shields.io/badge/TypeScript-5-3178C6?logo=typescript" alt="TypeScript"/>   <img src="https://img.shields.io/badge/PostgreSQL-Database-4169E1?logo=postgresql" alt="PostgreSQL"/> </p>

<img width="1920" height="1080" alt="image" src="https://github.com/user-attachments/assets/32a52055-3587-463e-adc9-48871a9602e1" /> <img width="1920" height="1080" alt="Screenshot 2026-12-23 193711" src="https://github.com/user-attachments/assets/e02ca536-fd34-4fd9-acf3-53b59fa2a066" />


# BriefReady


**BriefReady turns client requests into an evidence-backed project brief.** It helps teams separate confirmed scope from AI suggestions, review proposed scope changes, and keep decisions and brief versions traceable.

**Live application:** [www.briefready.in](https://www.briefready.in)

## What it does

- Analyze a client request and organize extracted requirements by classification and approval status.
- Keep source evidence attached to requirements so reviewers can see where each item came from.
- Edit, approve, reject, and remove requirements, and answer clarification questions.
- Compare later client requests with approved requirements to identify additions, conflicts, and removals.
- Review scope proposals; accepted changes enter the brief’s review flow, while rejected proposals remain recorded.
- Explore requirement provenance and browse brief version history.

The AI service proposes structured findings. The Spring Boot API validates and persists application data in PostgreSQL and remains the source of truth for saved status and history.

## Application pages

| Path | Purpose |
|---|---|
| `/` | Project overview and dashboard |
| `/brief` | Requirements, evidence, decisions, and clarifications |
| `/scope-drift` | Analyze new requests and review proposed scope changes |
| `/graph` | Explore the project provenance graph |
| `/history` | Review saved brief versions and changes |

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
- Apply `V1__scope_drift_brief_lifecycle.sql` and `V2__brief_version_semantic_components.sql` to the database, then set `DDL_AUTO=validate`.
- Use a Java 25 runtime for the Spring API.

**Access note:** The current application has no sign-in or per-user data isolation. Do not store confidential client information in a publicly accessible deployment. CORS does not provide authentication.

## Repository map

```text
frontend/   React application, routes, UI, and API client
backend/    Spring Boot API, validation, persistence, and migrations
ai-service/ FastAPI analysis endpoints and Groq integration
docs/       Application API and AI contract documentation
compose.yaml Local multi-service deployment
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
