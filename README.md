# BriefReady

BriefReady turns informal client requests into structured, evidence-backed project briefs. It separates client-confirmed scope from AI suggestions and keeps unresolved decisions visible.

## Features

- Analyze a client request and extract classified requirements with exact evidence.
- Edit, approve, reject, and remove requirements; answer clarification questions.
- Browse the persisted requirement provenance graph and brief version history.
- Compare new requests with approved scope and review detected changes.
- Keep AI-generated scope changes pending until a person accepts or rejects them.

## Architecture

| Component | Stack | Local port |
|---|---|---:|
| Frontend | React, TypeScript, Vite | 5173 |
| Application API | Java 25, Spring Boot, Spring Data JPA | 8080 |
| AI service | Python, FastAPI | 8000 |
| Database | PostgreSQL | 5432 |

Spring Boot is the application API and persistence authority. It validates AI output before saving it. The AI request/response contract is documented in [`docs/api-contract.md`](docs/api-contract.md); application routes are in [`docs/application-api.md`](docs/application-api.md).

## Local development

Requirements: Java 25, Node.js/npm, Python 3, and PostgreSQL.

1. Create a PostgreSQL database named `briefready`. The backend defaults to the local database URL; set `DB_USERNAME` and `DB_PASSWORD` before starting it.
2. Start the AI service from `ai-service`:

   ```powershell
   py -m venv .venv
   .\.venv\Scripts\Activate.ps1
   pip install -r requirements.txt
   $env:GROQ_API_KEY = "your-groq-api-key"
   uvicorn main:app --reload --port 8000
   ```

3. Start the backend from `backend`:

   ```powershell
   $env:DB_URL = "jdbc:postgresql://localhost:5432/briefready"
   $env:DB_USERNAME = "postgres"
   $env:DB_PASSWORD = "your-local-database-password"
   $env:AI_SERVICE_URL = "http://localhost:8000"
   .\mvnw.cmd spring-boot:run
   ```

   The backend creates/updates the development schema with Hibernate. SQL logging is off by default; set `SHOW_SQL=true` when debugging.

4. Start the frontend from `frontend`:

   ```powershell
   npm ci
   $env:VITE_API_BASE_URL = "http://localhost:8080/api/v1"
   npm run dev
   ```

Open `http://localhost:5173`. The AI service requires a valid `GROQ_API_KEY` for live analysis; no production AI response is hardcoded.

## Deployment

Deploy PostgreSQL, the AI service, the Spring API, and the static frontend as separate services. Keep PostgreSQL private to the application network and use HTTPS for public services.

### PostgreSQL

- Create a managed PostgreSQL database and a dedicated application user.
- Provide the backend JDBC URL in `DB_URL`, for example `jdbc:postgresql://<private-host>:5432/<database>`.
- Configure `DB_USERNAME` and `DB_PASSWORD` as secrets in the hosting provider.
- Back up the database, then apply `backend/src/main/resources/db/migration/V1__scope_drift_brief_lifecycle.sql` followed by `backend/src/main/resources/db/migration/V2__brief_version_semantic_components.sql`. Confirm the existing schema matches the migrations first. The repository does not run SQL migrations automatically; Hibernate `DDL_AUTO=update` is not a substitute for these deployment migrations.

### AI service

- Set the service root to `ai-service`.
- Install dependencies with `pip install -r requirements.txt`.
- Start with `uvicorn main:app --host 0.0.0.0 --port ${PORT:-8000}`.
- Set `GROQ_API_KEY` as a secret. Do not commit `.env` files or API keys.
- Set the backend's `AI_SERVICE_URL` to the AI service's private HTTPS/internal URL.

### Spring Boot API

- Build from `backend` with `./mvnw clean package`; run `java -jar target/backend-0.0.1-SNAPSHOT.jar`.
- Configure `DB_URL`, `DB_USERNAME`, `DB_PASSWORD`, `AI_SERVICE_URL`, and `FRONTEND_ORIGIN`.
- Set `DDL_AUTO=validate` in production after applying the SQL migrations; `update` is intended only for local development.
- Set `PORT` if the host provides a dynamic listening port.
- The project currently targets Java 25 in `backend/pom.xml`; choose a runtime that supports Java 25.

### Frontend

- Build from `frontend` with `npm ci` and `npm run build`; publish the generated `dist` directory.
- Set `VITE_API_BASE_URL` at build time to the public API origin plus `/api/v1`, for example `https://api.example.com/api/v1`.
- Configure the static host to serve `index.html` for client-side routes such as `/brief`, `/graph`, `/scope-drift`, and `/history`.
- Set the backend `FRONTEND_ORIGIN` to the exact deployed frontend origin.

The application currently has no sign-in or per-user data isolation. A public deployment is usable without a judge account, but anyone with access to the API can read or change demo project data. Do not put confidential client requests or production credentials into a public demo. CORS is not authentication.

## Verification

```powershell
Set-Location backend
.\mvnw.cmd test

Set-Location ..\frontend
npm run lint
npm run build
```
