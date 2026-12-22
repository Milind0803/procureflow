# Architecture

## Style: modular monolith
One deployable, one database, packages by business domain. Transactions stay simple (approving a PO updates approval, order, audit and notification atomically), which microservices would turn into a distributed-consistency problem.

```
com.procureflow
├── common        errors, response envelope, audit, file storage, config, seeding
├── security      filter chain, JWT, rate limiting
├── auth          users, roles, tokens
├── supplier      profiles, documents
├── requisition   employee purchase requests
├── rfq           RFQs, items, invitations
├── quotation     bids, comparison, award
├── po            purchase orders, deliveries, PDF
├── approval      generic workflow engine
├── invoice       upload, extraction, matching, decisions
├── ai            Gemini client, tools, chat
├── analytics     read-only SQL reporting
├── notification  in-app and email
└── domain        pure Java rules (no Spring), unit-testable
```
Each domain holds its controller, service, repository, entity and DTOs.

```
frontend/src
├── api.ts        Axios, token refresh, formatting
├── auth.tsx      session context
├── ui.tsx        table, dialog, toast, states
├── Layout.tsx    sidebar and top bar
├── main.tsx      routes and role guards
└── pages/        one file per area
```

## Request path
nginx → RateLimitFilter / JwtAuthFilter → `@PreAuthorize` → controller (validation only) → service (`@Transactional`, ownership checks) → repository.

Role annotations answer "may this role call it". Services answer "may this user touch this record".

## Decoupling
The approval engine does not import purchase orders. It publishes `ApprovalDecided`; order and request services listen **in the same transaction**. Email listens **after commit** on another thread.

## Consistency and concurrency
| Risk | Protection |
|---|---|
| Two approvers act at once | `@Version` on approvals |
| Two invoices over-bill one PO | row lock on the PO, then re-check |
| Same invoice approved twice | partial unique index on approved invoices |
| Two POs for one quotation | partial unique index |
| Parallel refresh of one token | row lock; client runs one refresh at a time |
| Slow AI call holding a connection | upload calls Gemini outside the transaction |

## Security notes
- Self-registration is limited to EMPLOYEE and SUPPLIER
- Access token in memory (15 min); refresh token hashed in the database, sent as HttpOnly SameSite=Strict cookie
- User status and roles are read per request, so suspension is immediate
- Uploads are typed by magic bytes, renamed, and served as attachments
- No secrets in code; start-up fails without them

## Extracting services later
Start with `ai` and `notification` (no writes to core data), then `invoice`. That requires replacing in-process events with a broker plus an outbox, and replacing cross-module repository access with APIs. Today some services read other modules' repositories; that is the first thing to tighten.
