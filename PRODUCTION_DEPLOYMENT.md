# Carbon Tracker — Production Deployment Guide

> **Security notice:** Never commit real passwords, API keys, JWT secrets, OAuth client secrets, or database credentials to Git. Always supply secrets via environment variables or a secret manager.

---

## 1. System Architecture

```text
Internet (HTTPS / TLS Termination — Caddy, Nginx, Traefik, or Cloud ALB)
        │
        ▼
Frontend Container (Nginx 1.27 Alpine, port 80)
  ├── Static React/Vite SPA + PWA (dist/)
  ├── Reverse proxy /api/*           ──► Backend Container (Spring Boot, port 8080)
  ├── Reverse proxy /oauth2/*        ──► Backend Container (Spring Boot, port 8080)
  └── Reverse proxy /login/oauth2/*  ──► Backend Container (Spring Boot, port 8080)
                                              ├── PostgreSQL 16 (Flyway-managed schema)
                                              ├── Redis 7 (cache + OAuth2 auth codes)
                                              ├── Persistent volume (/app/uploads)
                                              ├── Google OAuth2
                                              ├── Gemini API (Recommendations + 3 Chatbots)
                                              └── Gmail / SMTP
```

All three portals (**Individual User**, **Admin**, **Organization**) run from one frontend deployment and share one backend API with strict role-based isolation (`ROLE_USER`, `ROLE_ADMIN`, `ROLE_ORGANIZATION`).

---

## 2. Required Software and Versions

| Component | Version |
| --- | --- |
| Java (Backend) | Eclipse Temurin **21** |
| Node.js (Frontend build) | **20+** (Dockerfile uses **22-alpine**) |
| PostgreSQL | **16+** |
| Redis | **7+** |
| Docker & Docker Compose | Engine **24+**, Compose **v2+** |
| Reverse Proxy / TLS | Caddy, Nginx, Traefik, or cloud load balancer |

---

## 3. Environment Variables

Copy [backend/.env.example](backend/.env.example) to `backend/.env` and fill every placeholder before starting production.

Key mandatory variables (`SPRING_PROFILES_ACTIVE=prod` fails fast if missing):

- `SPRING_DATASOURCE_URL`, `SPRING_DATASOURCE_USERNAME`, `SPRING_DATASOURCE_PASSWORD`
- `REDIS_HOST`, `REDIS_PORT`, `REDIS_PASSWORD`
- `JWT_SECRET` (**>= 32 bytes / 256 bits**; generate with `openssl rand -base64 48`)
- `FRONTEND_URL`, `CORS_ALLOWED_ORIGINS` (comma-separated, **no `localhost` or wildcard ngrok**)
- `OAUTH2_REDIRECT_URI` (e.g. `https://carbon.example.com/oauth2/redirect`)
- `OAUTH2_FAILURE_REDIRECT_URI` (e.g. `https://carbon.example.com/login`)
- `GOOGLE_CLIENT_ID`, `GOOGLE_CLIENT_SECRET`
- `GEMINI_API_KEY` (AI Recommendations — **kept separate**)
- `CARBON_CHATBOT_GEMINI_API_KEY` (shared across Individual, Admin, and Organization AI Assistants)
- `MAIL_HOST`, `MAIL_PORT`, `MAIL_USERNAME`, `MAIL_PASSWORD`

Optional tuning variables:
- `DB_POOL_MAX_SIZE` (default `20`), `DB_POOL_MIN_IDLE` (default `5`)
- `AUTH_RATE_LIMIT_RPM` (default `30`), `AI_RATE_LIMIT_RPM` (default `15`)
- `CARBON_ADMIN_NOTIFICATION_EMAILS` (comma-separated admin email alert recipients)
- `NOTIFICATION_RETENTION_DAYS` (default `7`)
- `ROUTINES_TIMEZONE` (default `Asia/Kolkata`)

Frontend build-time variable ([frontend/.env.example](frontend/.env.example)):
- `VITE_API_BASE_URL=/api` (recommended when served behind Nginx reverse proxy)

---

## 4. Database Setup (PostgreSQL)

1. Create a dedicated database and least-privilege user:
   ```sql
   CREATE DATABASE carbon_tracker;
   CREATE USER carbon_app WITH ENCRYPTED PASSWORD '<strong-password>';
   GRANT ALL PRIVILEGES ON DATABASE carbon_tracker TO carbon_app;
   ```
2. Flyway runs automatically on backend startup (`classpath:db/migration`, `V1`–`V23`), with `spring.jpa.hibernate.ddl-auto=validate` and `spring.flyway.validate-on-migrate=true`.
3. Never delete or modify previously applied migration files.

---

## 5. Redis Setup

- Enable password authentication (`--requirepass`) and append-only persistence (`--appendonly yes`).
- Set `REDIS_HOST`, `REDIS_PORT`, and `REDIS_PASSWORD`.
- Do not expose Redis port `6379` publicly.
- If Redis is temporarily unreachable, Spring cache falls back gracefully to PostgreSQL while OAuth2 single-use code exchange requires Redis availability.

---

## 6. Backend Production Startup

Build and run the executable JAR without Docker:

```bash
cd backend
./mvnw clean package -DskipTests
SPRING_PROFILES_ACTIVE=prod java -XX:MaxRAMPercentage=75.0 -XX:+UseG1GC -jar target/carbondet-0.0.1-SNAPSHOT.jar
```

On Windows PowerShell:

```powershell
cd backend
.\mvnw.cmd clean package -DskipTests
$env:SPRING_PROFILES_ACTIVE="prod"
java -XX:MaxRAMPercentage=75.0 -XX:+UseG1GC -jar target\carbondet-0.0.1-SNAPSHOT.jar
```

---

## 7. Frontend Production Build

```bash
cd frontend
npm ci
VITE_API_BASE_URL=/api npm run build
```

Serve `frontend/dist/` via Nginx (see `frontend/nginx.conf`), forwarding `/api/`, `/oauth2/`, and `/login/oauth2/` to the backend service. Never expose `vite` dev server publicly in production.

---

## 8. Docker Deployment Instructions

1. Copy and populate secrets:
   ```bash
   cp backend/.env.example backend/.env
   # Edit backend/.env with strong production credentials
   ```
2. Build and start the full stack:
   ```bash
   docker compose --env-file backend/.env -f docker-compose.prod.yml up -d --build
   ```
3. Check service health:
   ```bash
   docker compose -f docker-compose.prod.yml ps
   docker compose -f docker-compose.prod.yml logs -f backend
   ```
4. Persistent volumes created automatically:
   - `postgres_data` (`/var/lib/postgresql/data`)
   - `redis_data` (`/data`)
   - `org_uploads` (`/app/uploads` — organization logos and verification documents)

*(For multi-node horizontal scaling, migrate `/app/uploads` to S3/GCS object storage and move rate-limiting counters to Redis.)*

---

## 9. Domain and HTTPS Configuration

Terminate TLS in front of the frontend container (e.g. Caddy, Nginx + Certbot/Let's Encrypt, Cloudflare, or cloud ALB):
- Forward `Host`, `X-Forwarded-For`, `X-Forwarded-Host`, and `X-Forwarded-Proto: https`.
- Enforce HTTPS redirect and HSTS at the TLS terminator.
- Ensure `FRONTEND_URL`, `CORS_ALLOWED_ORIGINS`, `OAUTH2_REDIRECT_URI`, and `OAUTH2_FAILURE_REDIRECT_URI` all use `https://`.

---

## 10. Google OAuth2 Production Configuration

In **Google Cloud Console → APIs & Services → Credentials → OAuth 2.0 Client ID**:
1. Add Authorized redirect URI:
   ```text
   https://<your-production-domain>/login/oauth2/code/google
   ```
2. Add Authorized JavaScript origin (if required):
   ```text
   https://<your-production-domain>
   ```
3. Ensure `OAUTH2_REDIRECT_URI=https://<your-production-domain>/oauth2/redirect` and `OAUTH2_FAILURE_REDIRECT_URI=https://<your-production-domain>/login`.
4. Note: `carbon.security.allow-ngrok-origins=false` is enforced in `application-prod.properties`, so untrusted `X-Forwarded-Host` headers are rejected.

---

## 11. SMTP Configuration

- For Gmail, enable 2-Step Verification and generate an **App Password**.
- Set `MAIL_USERNAME` and `MAIL_PASSWORD` (STARTTLS required on port `587`, 10s timeouts configured).
- Email delivery failures are logged and do not roll back core user registration, ticket creation, or organization workflows.

---

## 12. Gemini API Configuration

Two separate keys are preserved intentionally:
- `GEMINI_API_KEY` — used exclusively by **AI Recommendations** (sent via `x-goog-api-key` header, never in URL query strings).
- `CARBON_CHATBOT_GEMINI_API_KEY` — shared across **Individual**, **Admin**, and **Organization** AI Assistants.

Configure per-minute limits via `AI_RATE_LIMIT_RPM`, `CARBON_CHATBOT_RATE_LIMIT_RPM`, `ADMIN_CHATBOT_RATE_LIMIT_RPM`, and `ORGANIZATION_CHATBOT_RATE_LIMIT_RPM`.

---

## 13. Backup and Recovery

- **PostgreSQL backup:**
  ```bash
  docker exec carbon-tracker-postgres pg_dump -U "$SPRING_DATASOURCE_USERNAME" -d carbon_tracker -Fc > backup_$(date +%F).dump
  ```
- **PostgreSQL restore:**
  ```bash
  cat backup_YYYY-MM-DD.dump | docker exec -i carbon-tracker-postgres pg_restore -U "$SPRING_DATASOURCE_USERNAME" -d carbon_tracker --clean --if-exists
  ```
- **Uploads backup:** Archive the `org_uploads` Docker volume (or `/app/uploads`) regularly alongside database backups.
- Schedule daily automated backups and periodically test restores in a staging environment.

---

## 14. Health Monitoring

Spring Boot Actuator exposes minimal safe endpoints:
- `GET /actuator/health` — overall UP/DOWN status (public, details hidden when unauthenticated).
- `GET /actuator/health/liveness` — container liveness probe.
- `GET /actuator/health/readiness` — database & Redis readiness probe (used by Docker `HEALTHCHECK`).
- `GET /actuator/info` — restricted to `ROLE_ADMIN`.
- All other actuator endpoints are blocked from public access.

Backend logs run at `INFO` level with `spring.jpa.show-sql=false`, `server.error.include-stacktrace=never`, and global exception logging inside `GlobalExceptionHandler`.

---

## 15. Troubleshooting

| Symptom | Check |
| --- | --- |
| Backend exits immediately on startup | Confirm `SPRING_PROFILES_ACTIVE=prod` and all mandatory vars (`JWT_SECRET` >= 32 bytes, DB, Redis, OAuth2, Gemini, SMTP) are set. |
| Google OAuth2 `redirect_uri_mismatch` | Verify `https://<domain>/login/oauth2/code/google` matches Google Cloud Console exactly and TLS proxy forwards `X-Forwarded-Proto: https`. |
| CORS error on API calls | Ensure `CORS_ALLOWED_ORIGINS` matches your exact `https://<domain>` origin with no trailing slash. |
| `429 Too Many Requests` | Rate limit triggered (`AUTH_RATE_LIMIT_RPM` / `AI_RATE_LIMIT_RPM`); wait 60s or tune env vars. |
| AI Assistant returns 503/busy | Check `CARBON_CHATBOT_GEMINI_API_KEY` quota/billing; backend degrades gracefully without crashing. |
| Stale frontend after deploy | Nginx serves `index.html` and `sw.js` with `no-store`; verify reverse proxy does not override those `Cache-Control` headers. |
