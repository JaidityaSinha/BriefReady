# BriefReady frontend

The frontend is a React and TypeScript single-page application built with Vite. It provides the shared project brief, project history and graphs, Scope Drift and Adversarial workflows, authentication, and Team Access.

For full-stack setup, database and email configuration, project behavior, and local demo-account guidance, see the [repository README](../README.md).

## Local development

From this directory, install the locked dependencies and start the Vite development server:

```powershell
npm ci
npm run dev
```

The frontend is served at `http://localhost:5173`. The application API defaults to `http://localhost:8080/api/v1`; set `VITE_API_BASE_URL` in a local frontend `.env` file when using a different API URL. Do not put backend secrets such as SMTP credentials in frontend environment variables.

## Verification

```powershell
npm run build
npm run lint
```

The build command runs TypeScript project checks before producing the Vite production bundle. The lint command runs ESLint across the frontend.
