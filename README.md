# SolarVision AI

[![CI](https://github.com/ShashiniRW/solarvision-ai/actions/workflows/ci.yml/badge.svg?branch=main)](https://github.com/ShashiniRW/solarvision-ai/actions/workflows/ci.yml)
[![Live demo](https://img.shields.io/badge/live%20demo-solarvision.duckdns.org-f59e0b)](https://solarvision.duckdns.org)
[![Status](https://img.shields.io/badge/status-page-22c55e)](https://stats.uptimerobot.com/OSg6ay1IXN)

**AI-powered operations platform for a solar energy company.** It monitors every site in real time,
detects faults and underperformance, organises maintenance work, and answers maintenance questions
with an AI assistant grounded in the company's own guides.

🌐 **Live demo:** <https://solarvision.duckdns.org>. On the sign-in page, click **Manager**, **Engineer**,
**Technician** or **Customer** to explore. No password is needed.

📈 **Uptime:** [public status page](https://stats.uptimerobot.com/OSg6ay1IXN)

![Dashboard](docs/screenshots/dashboard.png)

---

## Contents

- [Features](#features)
- [Screenshots](#screenshots)
- [Architecture](#architecture)
- [Tech stack](#tech-stack)
- [Engineering highlights](#engineering-highlights)
- [Run it locally](#run-it-locally)
- [Backups](#backups)
- [API documentation](#api-documentation)
- [Project structure](#project-structure)
- [Design decisions](#design-decisions)
- [Roadmap](#roadmap)

## Features

**Monitoring**
- Live dashboard: alerts, inspections, energy today and active equipment, updated in real time (Server-Sent Events)
- Live energy flow (sun → panels → inverters → grid) and a "sites today" table with the problem sites first
- Map of all sites, and a **3D digital twin** of each site (React Three Fiber)
- Solar forecast for each site from live weather data (Open-Meteo)

**AI**
- **Anomaly detection:** finds equipment that produces far less energy than expected over several days
- **AI assistant (RAG):** answers maintenance and how-to questions from the company's guides, with the sources it used (Gemini + Qdrant vector search)
- An evaluation set of questions to measure the assistant's answer quality

**Operations**
- Alerts from rules (over-temperature, voltage out of range, zero power, sustained underperformance) with an *open → acknowledged → resolved* workflow
- Inspections with a *scheduled → in progress → completed* workflow, results and findings
- Monthly reports per project: energy, best day and alerts, with **CSV download** and **print / PDF**

**Users and access**
- Five roles: **Admin, Manager, Engineer, Technician, Customer**. Each sees and changes only what it should
- Customers see only their own sites
- Accounts are created by an administrator; new users must replace their temporary password

## Screenshots

| | |
|---|---|
| ![Sign-in](docs/screenshots/login.png) **Sign-in** with one-click demo roles | ![Map](docs/screenshots/map.png) **Map** of all sites |
| ![3D digital twin](docs/screenshots/digital-twin.png) **3D digital twin** of a site | ![Alerts](docs/screenshots/alerts.png) **Alerts** workflow |
| ![Inspections](docs/screenshots/inspections.png) **Inspections** workflow | ![Reports](docs/screenshots/reports.png) **Monthly report** with CSV and PDF |

![AI assistant](docs/screenshots/ai-assistant.png)
**AI assistant:** answers are grounded in the company's guides and show their sources.

## Architecture

```mermaid
flowchart TB
    user([Browser]) -->|HTTPS| caddy[Caddy<br/>reverse proxy + TLS]
    caddy --> fe[Frontend<br/>Next.js 16]
    fe -->|REST + JWT| be[Backend<br/>Spring Boot 4 · Java 25]
    fe -.->|live events SSE| be
    be --> db[(PostgreSQL 18)]
    be -->|internal API key| ai[AI service<br/>FastAPI · Python 3.14]
    be --> weather[Open-Meteo<br/>weather API]
    ai --> qdrant[(Qdrant<br/>vector database)]
    ai --> gemini[Google Gemini]
```

- **Only Caddy is public.** It serves HTTPS (Let's Encrypt) and forwards to the frontend. The backend, AI service and databases are reachable only inside the Docker network.
- **The frontend talks to the backend from the server side**, so the JWT stays in an HTTP-only cookie and is never exposed to browser JavaScript.
- **The AI service is internal.** Only the backend can call it, using a shared key.

## Tech stack

| Layer | Technologies |
|---|---|
| Frontend | Next.js 16, React 19, TypeScript, Tailwind CSS, shadcn/ui, Recharts, Leaflet, Three.js / React Three Fiber |
| Backend | Java 25, Spring Boot 4.1, Spring Security (JWT), Spring Data JPA, Flyway, Actuator, springdoc OpenAPI |
| AI service | Python 3.14, FastAPI, Pydantic, Google Gemini, Qdrant, uv, Ruff, pytest |
| Data | PostgreSQL 18, Qdrant |
| DevOps | Docker, Docker Compose, Caddy, GitHub Actions, Oracle Cloud (Ubuntu 24.04, ARM), UptimeRobot |

## Engineering highlights

- **Testing:** 187 backend tests (JUnit 5, Mockito, Testcontainers with a real PostgreSQL) and a pytest suite for the AI service
- **CI:** GitHub Actions runs the backend, frontend (lint + build) and AI service (Ruff + pytest) checks on every pull request
- **Protected main branch:** changes go through pull requests, all 3 checks must pass, and merges are squash-only
- **Security:** BCrypt passwords, stateless JWT, role-based rules on every endpoint (secure by default), deactivated users lose access at once, limited failed sign-ins (per account and per visitor), temporary passwords must be changed before using the API, constant-time login against user enumeration, no public sign-up
- **Database migrations** with Flyway, so the schema is versioned like code
- **Containers:** multi-stage Docker images that run as non-root users, with health checks and start-up order (database → backend → frontend → Caddy)
- **Production:** HTTPS with automatic certificates, secrets only in a server-side `.env`, first administrator created from server settings at start-up
- **Demo mode:** a sensor simulator produces live readings, and the demo data resets every night at 03:00 (Sri Lanka time)
- **Monitoring:** health endpoints (`/actuator/health`, `/health`) and an external uptime monitor with email alerts
- **Backups and logs:** nightly database backups kept for 14 days, and size-limited container logs so the disk never fills up

## Run it locally

You need **Docker Desktop**.

```bash
git clone https://github.com/ShashiniRW/solarvision-ai.git
cd solarvision-ai
cp .env.example .env
```

Fill in `.env`: `DB_PASSWORD`, `JWT_SECRET` (at least 32 characters), `AI_INTERNAL_API_KEY` and `DEMO_PASSWORD`.
`GEMINI_API_KEY` is optional; without it, everything works except the AI assistant.

```bash
docker compose up -d --build
```

Open <http://localhost:3000> and click a demo role. To load the assistant's guides into Qdrant once:

```bash
docker compose exec ai-service python -m solarvision_ai_service.knowledge
```

Stop with `docker compose down` (add `-v` to also delete the data).

## Backups

The `db-backup` service saves the database every night at 02:30 (Sri Lanka time) into `./backups`
on the server and keeps the last 14 days (`BACKUP_KEEP_DAYS` in `.env`).

```bash
# list the backups
ls -lh backups/

# make one now
docker compose exec db-backup sh -c 'pg_dump --format=custom --file=/backups/manual-$(date -u +%Y-%m-%dT%H%MZ).dump'

# restore one (replaces the current data)
docker compose stop backend
docker compose exec -T db pg_restore --clean --if-exists -U solarvision -d solarvision_db < backups/<file>.dump
docker compose start backend
```

Copy a backup to your own computer from time to time, so a copy survives even if the server is lost:
`scp <server>:solarvision-ai/backups/<file>.dump .`

## API documentation

- The OpenAPI 3.1 specification is in [`docs/openapi.yaml`](docs/openapi.yaml) (about 40 endpoints)
- When the backend runs in development mode, Swagger UI is at <http://localhost:8080/swagger-ui.html>. It is switched off in production.

## Project structure

```text
solarvision-ai/
├── backend/        Spring Boot API: security, monitoring, alerts, inspections, reports, users
├── frontend/       Next.js web app
├── ai-service/     FastAPI: anomaly detection and the RAG assistant (+ knowledge/ guides)
├── deploy/         Caddyfile for production
├── docs/           OpenAPI specification and screenshots
├── docker-compose.yml        all services
└── docker-compose.prod.yml   production additions (Caddy, HTTPS)
```

## Design decisions

- **One company, not SaaS.** SolarVision is built for a single solar company and its customers, so there is no public sign-up and an administrator manages accounts.
- **Demo mode only for evaluation environments.** The one-click demo accounts, sensor simulator and nightly reset exist so recruiters and reviewers can explore safely. A real deployment turns them off with `DEMO_ENABLED=false`.
- **The AI assistant cites its sources**, and the interface reminds users to follow safety rules for electrical work.

## Roadmap

- Refresh tokens (short-lived access tokens that can be revoked)
- Password reset by email
- A "My profile" page
- Real sensor devices with their own credentials

## Author

**Shashini Dileka**, final-year Software Engineering undergraduate, The Open University of Sri Lanka

GitHub: [@ShashiniRW](https://github.com/ShashiniRW)
