# REST API (`/api/v1`)

Full request and response schemas: Swagger UI at `/swagger-ui.html`. DTO classes are the `*Dtos.java` files.

## Conventions
Auth header: `Authorization: Bearer <accessToken>` on everything except `/auth/**`.
```json
{ "success": true, "data": {}, "timestamp": "2026-12-22T14:45:00Z" }
{ "success": false, "code": "VALIDATION_FAILED", "message": "Please correct the highlighted fields",
  "errors": { "budget": "must be greater than 0" }, "timestamp": "2026-12-22T14:45:00Z" }
```
Lists accept `page`, `size` (max 100) and `sort=field,asc|desc`, returning `items, page, size, totalItems, totalPages`.

Common errors: 400 validation · 401 no or expired token · 403 role or rule · 404 missing **or not yours** · 409 wrong state or duplicate · 413 file over 5 MB · 429 rate limit · 503 AI unavailable.

Roles: A = SUPER_ADMIN, P = PROCUREMENT_MANAGER, F = FINANCE_MANAGER, E = EMPLOYEE, S = SUPPLIER.

## Endpoints

### Auth (public, 20 requests/min per IP except refresh and logout)
| Method and path | Request | Response | Rules and errors |
|---|---|---|---|
| POST /auth/register | email, password, fullName, role | UserView | role E or S only (403); 409 duplicate |
| POST /auth/login | email, password | accessToken, user + cookie | 401; 429 after 5 failures for 15 min |
| POST /auth/refresh | cookie | new accessToken + cookie | 401; reuse revokes the session family |
| POST /auth/logout | cookie | - | |
| POST /auth/forgot-password | email | same message always | |
| POST /auth/reset-password | token, password | message | 400 invalid or used |

### Users
| Path | Roles | Notes |
|---|---|---|
| GET, PUT /users/me | any | PUT: fullName |
| POST /users/me/password | any | currentPassword, newPassword |
| GET /users?q=, POST /users, PUT /users/{id} | A | PUT: status, roles |
| GET /audit-logs?entityType= | A | |
| GET /notifications, POST /notifications/{id}/read | any | own only |

### Suppliers
| Path | Roles | Notes |
|---|---|---|
| GET /suppliers?q=&category=&status= | A P F | |
| GET /suppliers/me | S | |
| GET /suppliers/{id} | A P F, S own | |
| POST /suppliers, PUT /suppliers/{id} | A P S | GSTIN and PAN format validated; 409 duplicate |
| PATCH /suppliers/{id}/status | A P | status, reason (required unless APPROVED) |
| GET, POST /suppliers/{id}/documents; GET .../{docId} | A P S own (F read) | multipart `file`, `docType`; PDF/PNG/JPEG |

### Purchase requests
| Path | Roles | Notes |
|---|---|---|
| GET /purchase-requests | A P F E | E sees own |
| POST /purchase-requests | A P F E | title, justification, itemName, quantity, estimatedAmount |
| POST /purchase-requests/{id}/convert | A P | APPROVED only; returns RFQ id |

### RFQs and quotations
| Path | Roles | Notes |
|---|---|---|
| GET /rfqs?q=&status=, GET /rfqs/{id} | A P F S | S: invited, non-draft, no budget |
| POST /rfqs, PUT, DELETE /rfqs/{id} | A P | edit and delete DRAFT only |
| POST /rfqs/{id}/publish, /close | A P | |
| POST /rfqs/{id}/invite-suppliers | A P | supplierIds; approved suppliers only |
| GET /rfqs/{id}/compare | A P F | 409 before bidding closes |
| POST /quotations, PUT /quotations/{id} | S | before deadline; every item priced once |
| GET /quotations/mine | S | |
| GET /quotations/{id}, /{id}/history | A P F S | sealed for buyers until close |
| POST /quotations/{id}/select | A P | after close |

### Purchase orders
| Path | Roles | Notes |
|---|---|---|
| GET /purchase-orders?status=, /{id}, /{id}/pdf, /{id}/history | A P F S | S sees sent orders only |
| POST /purchase-orders | A P | quotationId, expectedDeliveryDate? |
| POST /{id}/submit, /send, /cancel | A P | state machine (409) |
| POST /{id}/approve, /reject | A P F | acts on the pending level |
| POST /{id}/deliveries | A P | items: itemId, quantity |
| POST /{id}/rating | A P | rating 1-5, qualityScore 0-100, once |

### Invoices
| Path | Roles | Notes |
|---|---|---|
| POST /invoices/upload | A F S | multipart `file`; `supplierId` for staff |
| GET /invoices?q=&status=, /{id}, /{id}/file | A P F S | S: own, without findings |
| PUT /invoices/{id} | A F | correct extracted fields |
| POST /{id}/validate | A F | runs matching rules |
| POST /{id}/approve | A F | not the uploader; comment required if flagged |
| POST /{id}/reject | A F | comment required |

### Approvals, AI, analytics
| Path | Roles | Notes |
|---|---|---|
| GET /approvals/pending, /approvals/history?type=&entityId= | A P F | |
| POST /approvals/{id}/approve, /reject | A P F | reject needs comment; no self-approval |
| GET, POST /approval-workflows | A | name, entityType, minAmount, steps |
| POST /ai/chat | A P F | message, history; 10/min |
| POST /ai/supplier-recommendation | A P F | item, limit; no LLM |
| POST /ai/invoice-analysis | A P F | invoiceId |
| GET /analytics/overview, /spending?months=, /suppliers | A P F | |

## Examples
```http
POST /api/v1/rfqs
{ "title": "Laptops for new joiners", "budget": 600000, "deadline": "2027-01-10T12:00:00Z",
  "items": [ { "itemName": "Laptop", "quantity": 10, "unit": "pcs" } ] }

201 { "success": true, "data": { "id": 1, "status": "DRAFT", "biddingClosed": false, "invitations": [] } }
```
```http
POST /api/v1/quotations
{ "rfqId": 1, "taxRate": 18, "deliveryDays": 10, "warrantyMonths": 36,
  "items": [ { "rfqItemId": 1, "unitPrice": 48500 } ] }

201 { "success": true, "data": { "id": 1, "subtotal": 485000.00, "totalAmount": 572300.00, "revision": 1 } }
```
```http
POST /api/v1/invoices/1/approve
{ "comment": "" }

409 { "success": false, "code": "CONFLICT", "message": "An invoice with this number is already approved" }
```
