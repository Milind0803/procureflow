# Database design

Source of truth: `backend/src/main/resources/db/migration/V1__init.sql` (Flyway). Hibernate only validates.

```mermaid
erDiagram
  users ||--o{ user_roles : has
  roles ||--o{ user_roles : grants
  users ||--o{ refresh_tokens : owns
  users ||--o{ password_reset_tokens : requests
  users ||--o| suppliers : "logs in as"
  users ||--o{ notifications : receives
  users ||--o{ purchase_requests : raises
  suppliers ||--o{ supplier_documents : has
  rfqs ||--|{ rfq_items : lists
  rfqs ||--o{ rfq_invitations : sends
  suppliers ||--o{ rfq_invitations : receives
  rfqs ||--o{ quotations : collects
  suppliers ||--o{ quotations : submits
  quotations ||--|{ quotation_items : prices
  rfq_items ||--o{ quotation_items : "is priced by"
  quotations ||--o{ purchase_orders : becomes
  suppliers ||--o{ purchase_orders : fulfils
  purchase_orders ||--|{ purchase_order_items : contains
  suppliers ||--o{ invoices : bills
  purchase_orders ||--o{ invoices : "billed by"
  invoices ||--o{ invoice_items : contains
  invoices ||--o{ invoice_anomalies : flagged
  approval_workflows ||--|{ approval_workflow_steps : defines
```
`approvals` and `audit_logs` point to a record by `(entity_type, entity_id)`. This keeps one engine for all document types, at the cost of no foreign key on that pair.

## Key decisions
- **Money** is `NUMERIC(14,2)` / `BigDecimal`, never floating point
- **Copies on purpose:** PO items copy name and price so later edits cannot change an issued order. Invoices keep the supplier name and PO number *as printed*, separately from the linked ids
- **Unique:** user email, supplier GSTIN, one quotation per supplier per RFQ, PO number, one live PO per quotation, one approved invoice per supplier and number
- **Indexes** follow the filters used: status columns, foreign keys, pending approvals by role (partial index)
- **Checks** enforce valid statuses and `delivered_quantity <= quantity`
- **Added beyond the 20 required tables:** `purchase_requests`, `password_reset_tokens`, `invoice_anomalies`

## Changing the schema
Never edit an applied migration. Add `V2__description.sql`.
