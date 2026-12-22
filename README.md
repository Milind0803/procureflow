# ProcureFlow AI

AI-assisted Source-to-Pay (S2P) platform: purchase requests, suppliers, RFQs, quotations, purchase orders, invoices, approvals and analytics.

## Verification status (22 December 2026)

| Area | Status |
|---|---|
| Domain rules (scoring, invoice matching, PO state machine) | 11 JUnit tests run and passed |
| Database migration on PostgreSQL 16 | Run successfully |
| Analytics SQL | All 8 queries prepared successfully against the schema |
| Frontend | TypeScript check and production build passed; login and register pages load without errors |
| **Spring Boot backend** | **Not compiled or run yet** (Maven Central was unreachable where it was written). Checked only with `javac` for syntax and internal references |
| Other backend tests, Docker images, Gemini calls, CI | **Not run** |

Run the first build as described below and fix whatever it reports before presenting the project.

## Business problem
Procurement run on email and spreadsheets loses quotes, delays approvals, pays duplicate or inflated invoices and leaves no audit trail. ProcureFlow keeps the whole chain in one system, with controls at each money step.

## Features
- JWT login with rotating refresh tokens, reuse detection, BCrypt, password reset, RBAC (5 roles), login throttling
- Supplier onboarding, verification, documents, ratings
- Purchase requests and multi-level, amount-based approval workflows with separation of duties
- RFQs with sealed bidding, quotation revisions and weighted comparison
- Purchase orders with a state machine, partial deliveries and PDF
- Invoice upload, Gemini extraction, PO matching, duplicate and anomaly flags, human-only approval
- Read-only AI assistant with tool calling, and a deterministic supplier recommendation
- Role dashboards, notifications, email, audit log

## Stack
Java 21, Spring Boot 3.5, Spring Security, JPA/Hibernate, Flyway, PostgreSQL 16, Redis 7, Maven · React, TypeScript, Vite, Tailwind, React Router, Axios, React Hook Form, Zod, Recharts · Docker Compose, GitHub Actions, Swagger UI

Spring Boot 3.5 was chosen because the brief asked for 3.x. Its open-source support ended in mid-2026, so upgrading to 4.x is a planned improvement.

## Architecture
```mermaid
flowchart LR
  B[React SPA] -->|/api| N[nginx] --> A[Spring Boot modular monolith]
  A --> P[(PostgreSQL)]
  A --> R[(Redis: rate limits)]
  A --> M[SMTP / Mailpit]
  A -->|optional| G[Gemini API]
```
Details: [ARCHITECTURE.md](ARCHITECTURE.md) · ER diagram: [DATABASE_DESIGN.md](DATABASE_DESIGN.md)

## Run with Docker (Windows PowerShell)
Needs Docker Desktop only; no local Java or Node is required.
```powershell
cd procureflow
powershell -ExecutionPolicy Bypass -File .\setup.ps1   # creates .env, prints passwords
notepad .env                                           # optional: add GEMINI_API_KEY
docker compose up --build
```
| URL | What |
|---|---|
| http://localhost:3000 | Application |
| http://localhost:8080/swagger-ui.html | API explorer |
| http://localhost:8025 | Emails (password reset, notifications) |

Stop with `docker compose down`. Add `-v` only if you want to **erase the database**.

## Run for development
Needs JDK 21, Maven 3.9, Node 22, plus PostgreSQL, Redis and Mailpit (use Docker for these).
```powershell
docker run -d --name pf-db -e POSTGRES_USER=procureflow -e POSTGRES_DB=procureflow -e POSTGRES_PASSWORD=localdev -p 5432:5432 postgres:16-alpine
docker run -d --name pf-redis -p 6379:6379 redis:7-alpine
docker run -d --name pf-mail -p 1025:1025 -p 8025:8025 axllent/mailpit

cd backend
$env:DB_PASSWORD="localdev"
$env:JWT_SECRET="replace-with-at-least-32-random-characters"
$env:ADMIN_EMAIL="admin@demo.local"; $env:ADMIN_PASSWORD="<choose 10+ chars with a digit>"
$env:SEED_DEMO="true"; $env:DEMO_PASSWORD="<choose 10+ chars with a digit>"
mvn spring-boot:run
# second terminal
cd frontend; npm ci; npm run dev
```

## Environment variables
| Name | Required | Meaning |
|---|---|---|
| DB_PASSWORD | yes | PostgreSQL password |
| JWT_SECRET | yes | HMAC key, 32+ characters |
| ADMIN_EMAIL, ADMIN_PASSWORD | first run | Creates the first SUPER_ADMIN |
| SEED_DEMO, DEMO_PASSWORD | no | Demo users and three suppliers |
| GEMINI_API_KEY, GEMINI_MODEL | no | Chat and invoice extraction |
| COOKIE_SECURE | production | `true` behind HTTPS |
| DB_URL, DB_USER, REDIS_HOST, MAIL_HOST, FRONTEND_URL, UPLOAD_DIR | no | Connection overrides |

## Demo walkthrough
Demo users: `procurement@demo.local`, `finance@demo.local`, `employee@demo.local`, `supplier1@demo.local` to `supplier3@demo.local`.

1. **Employee**: raise a purchase request. **Procurement**, then **Finance**: approve it.
2. **Procurement**: "Create RFQ" from the request, invite two suppliers, publish.
3. **Suppliers 1 and 2** (use separate browser profiles): submit quotations.
4. **Procurement**: close the RFQ, compare, select, "Create PO", submit for approval.
5. **Admin** approves level 1 (the submitter cannot approve their own order), **Finance** approves level 2.
6. **Procurement**: send to supplier, record delivery, rate the supplier.
7. **Supplier**: upload the invoice. **Finance**: check the details (or type them if there is no API key), validate, approve.
8. Upload the same invoice again and validate: it is flagged and cannot be approved.

## Tests
```powershell
cd backend; mvn test        # unit tests; API tests also run if Docker is running
cd ..\frontend; npm run build
```

## API documentation
[API_DOCUMENTATION.md](API_DOCUMENTATION.md) and Swagger UI. AI design: [AI_DESIGN.md](AI_DESIGN.md). Interview notes: [INTERVIEW_PREP.md](INTERVIEW_PREP.md).

## Screenshots
Add after your first run: `docs/screenshots/` (dashboard, comparison, invoice flags, assistant).

## Known limitations and future work
- Uploaded files are on a local volume and are not virus-scanned; move to object storage with scanning
- List endpoints load related names per row (N+1); use projections
- Audit, notification, approval and purchase-request endpoints return flat entities; give them DTOs
- Email is fire-and-forget; add an outbox with retries
- One currency (INR); one tax rate per quotation; no purchase-order amendment flow
- No frontend tests; the JS bundle should be code-split
- Credit notes and cancellation of an approved invoice are not supported
