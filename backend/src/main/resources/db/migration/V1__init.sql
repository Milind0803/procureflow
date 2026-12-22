-- ProcureFlow AI: initial schema

CREATE TABLE users (
    id            BIGSERIAL PRIMARY KEY,
    email         VARCHAR(160) NOT NULL UNIQUE,
    password_hash VARCHAR(100) NOT NULL,
    full_name     VARCHAR(120) NOT NULL,
    status        VARCHAR(20)  NOT NULL DEFAULT 'ACTIVE' CHECK (status IN ('ACTIVE','SUSPENDED','DISABLED')),
    created_at    TIMESTAMPTZ  NOT NULL DEFAULT now(),
    updated_at    TIMESTAMPTZ  NOT NULL DEFAULT now()
);

CREATE TABLE roles (
    id   BIGSERIAL PRIMARY KEY,
    name VARCHAR(40) NOT NULL UNIQUE
);
INSERT INTO roles(name) VALUES ('SUPER_ADMIN'),('PROCUREMENT_MANAGER'),('FINANCE_MANAGER'),('EMPLOYEE'),('SUPPLIER');

CREATE TABLE user_roles (
    user_id BIGINT NOT NULL REFERENCES users(id) ON DELETE CASCADE,
    role_id BIGINT NOT NULL REFERENCES roles(id),
    PRIMARY KEY (user_id, role_id)
);

CREATE TABLE refresh_tokens (
    id         BIGSERIAL PRIMARY KEY,
    user_id    BIGINT      NOT NULL REFERENCES users(id) ON DELETE CASCADE,
    token_hash VARCHAR(64) NOT NULL UNIQUE,
    family_id  VARCHAR(36) NOT NULL,
    expires_at TIMESTAMPTZ NOT NULL,
    revoked    BOOLEAN     NOT NULL DEFAULT FALSE,
    created_at TIMESTAMPTZ NOT NULL DEFAULT now()
);
CREATE INDEX idx_refresh_family ON refresh_tokens(family_id);
CREATE INDEX idx_refresh_user ON refresh_tokens(user_id);

CREATE TABLE password_reset_tokens (
    id         BIGSERIAL PRIMARY KEY,
    user_id    BIGINT      NOT NULL REFERENCES users(id) ON DELETE CASCADE,
    token_hash VARCHAR(64) NOT NULL UNIQUE,
    expires_at TIMESTAMPTZ NOT NULL,
    used       BOOLEAN     NOT NULL DEFAULT FALSE
);

CREATE TABLE suppliers (
    id                   BIGSERIAL PRIMARY KEY,
    user_id              BIGINT UNIQUE REFERENCES users(id),
    company_name         VARCHAR(160) NOT NULL,
    contact_person       VARCHAR(120) NOT NULL,
    email                VARCHAR(160) NOT NULL UNIQUE,
    phone                VARCHAR(20)  NOT NULL,
    address              VARCHAR(400) NOT NULL,
    gst_number           VARCHAR(15)  NOT NULL UNIQUE,
    pan_number           VARCHAR(10)  NOT NULL,
    category             VARCHAR(80)  NOT NULL,
    status               VARCHAR(20)  NOT NULL DEFAULT 'PENDING' CHECK (status IN ('PENDING','APPROVED','REJECTED','SUSPENDED')),
    status_reason        VARCHAR(400),
    rating               NUMERIC(3,2) NOT NULL DEFAULT 0 CHECK (rating BETWEEN 0 AND 5),
    quality_score        NUMERIC(5,2) NOT NULL DEFAULT 0 CHECK (quality_score BETWEEN 0 AND 100),
    rating_count         INT          NOT NULL DEFAULT 0,
    sensitive_changed_at TIMESTAMPTZ,
    created_at           TIMESTAMPTZ  NOT NULL DEFAULT now(),
    updated_at           TIMESTAMPTZ  NOT NULL DEFAULT now()
);
CREATE INDEX idx_suppliers_status ON suppliers(status);
CREATE INDEX idx_suppliers_category ON suppliers(category);

CREATE TABLE supplier_documents (
    id           BIGSERIAL PRIMARY KEY,
    supplier_id  BIGINT       NOT NULL REFERENCES suppliers(id) ON DELETE CASCADE,
    doc_type     VARCHAR(40)  NOT NULL,
    file_name    VARCHAR(200) NOT NULL,
    content_type VARCHAR(80)  NOT NULL,
    storage_key  VARCHAR(120) NOT NULL,
    uploaded_at  TIMESTAMPTZ  NOT NULL DEFAULT now()
);
CREATE INDEX idx_docs_supplier ON supplier_documents(supplier_id);

CREATE TABLE approval_workflows (
    id          BIGSERIAL PRIMARY KEY,
    name        VARCHAR(100)  NOT NULL,
    entity_type VARCHAR(30)   NOT NULL CHECK (entity_type IN ('PURCHASE_REQUEST','PURCHASE_ORDER')),
    min_amount  NUMERIC(14,2) NOT NULL DEFAULT 0,
    active      BOOLEAN       NOT NULL DEFAULT TRUE
);
CREATE UNIQUE INDEX uq_workflow_active ON approval_workflows(entity_type, min_amount) WHERE active;

CREATE TABLE approval_workflow_steps (
    id            BIGSERIAL PRIMARY KEY,
    workflow_id   BIGINT      NOT NULL REFERENCES approval_workflows(id) ON DELETE CASCADE,
    step_order    INT         NOT NULL,
    required_role VARCHAR(40) NOT NULL,
    UNIQUE (workflow_id, step_order)
);

CREATE TABLE approvals (
    id            BIGSERIAL PRIMARY KEY,
    entity_type   VARCHAR(30)   NOT NULL,
    entity_id     BIGINT        NOT NULL,
    step_order    INT           NOT NULL,
    required_role VARCHAR(40)   NOT NULL,
    status        VARCHAR(20)   NOT NULL CHECK (status IN ('WAITING','PENDING','APPROVED','REJECTED','CANCELLED')),
    amount        NUMERIC(14,2) NOT NULL,
    requested_by  BIGINT        NOT NULL REFERENCES users(id),
    acted_by      BIGINT REFERENCES users(id),
    comment       VARCHAR(500),
    acted_at      TIMESTAMPTZ,
    version       BIGINT        NOT NULL DEFAULT 0,
    created_at    TIMESTAMPTZ   NOT NULL DEFAULT now()
);
CREATE INDEX idx_approvals_entity ON approvals(entity_type, entity_id);
CREATE INDEX idx_approvals_pending ON approvals(required_role) WHERE status = 'PENDING';

CREATE TABLE purchase_requests (
    id               BIGSERIAL PRIMARY KEY,
    title            VARCHAR(160)  NOT NULL,
    justification    VARCHAR(1000) NOT NULL,
    item_name        VARCHAR(160)  NOT NULL,
    quantity         INT           NOT NULL CHECK (quantity > 0),
    estimated_amount NUMERIC(14,2) NOT NULL CHECK (estimated_amount > 0),
    status           VARCHAR(20)   NOT NULL CHECK (status IN ('PENDING_APPROVAL','APPROVED','REJECTED','CONVERTED')),
    requested_by     BIGINT        NOT NULL REFERENCES users(id),
    created_at       TIMESTAMPTZ   NOT NULL DEFAULT now(),
    updated_at       TIMESTAMPTZ   NOT NULL DEFAULT now()
);
CREATE INDEX idx_pr_requester ON purchase_requests(requested_by);

CREATE TABLE rfqs (
    id          BIGSERIAL PRIMARY KEY,
    title       VARCHAR(160)  NOT NULL,
    description VARCHAR(2000),
    budget      NUMERIC(14,2) NOT NULL CHECK (budget > 0),
    deadline    TIMESTAMPTZ   NOT NULL,
    status      VARCHAR(20)   NOT NULL DEFAULT 'DRAFT' CHECK (status IN ('DRAFT','PUBLISHED','CLOSED','AWARDED')),
    created_by  BIGINT        NOT NULL REFERENCES users(id),
    created_at  TIMESTAMPTZ   NOT NULL DEFAULT now(),
    updated_at  TIMESTAMPTZ   NOT NULL DEFAULT now()
);
CREATE INDEX idx_rfqs_status ON rfqs(status);

CREATE TABLE rfq_items (
    id        BIGSERIAL PRIMARY KEY,
    rfq_id    BIGINT       NOT NULL REFERENCES rfqs(id) ON DELETE CASCADE,
    item_name VARCHAR(160) NOT NULL,
    quantity  INT          NOT NULL CHECK (quantity > 0),
    unit      VARCHAR(20)  NOT NULL DEFAULT 'pcs'
);
CREATE INDEX idx_rfq_items_rfq ON rfq_items(rfq_id);

CREATE TABLE rfq_invitations (
    id          BIGSERIAL PRIMARY KEY,
    rfq_id      BIGINT      NOT NULL REFERENCES rfqs(id) ON DELETE CASCADE,
    supplier_id BIGINT      NOT NULL REFERENCES suppliers(id),
    invited_at  TIMESTAMPTZ NOT NULL DEFAULT now(),
    UNIQUE (rfq_id, supplier_id)
);
CREATE INDEX idx_invite_supplier ON rfq_invitations(supplier_id);

CREATE TABLE quotations (
    id              BIGSERIAL PRIMARY KEY,
    rfq_id          BIGINT        NOT NULL REFERENCES rfqs(id),
    supplier_id     BIGINT        NOT NULL REFERENCES suppliers(id),
    tax_rate        NUMERIC(5,2)  NOT NULL CHECK (tax_rate >= 0),
    subtotal        NUMERIC(14,2) NOT NULL,
    total_amount    NUMERIC(14,2) NOT NULL,
    delivery_days   INT           NOT NULL CHECK (delivery_days > 0),
    warranty_months INT           NOT NULL DEFAULT 0 CHECK (warranty_months >= 0),
    notes           VARCHAR(1000),
    status          VARCHAR(20)   NOT NULL DEFAULT 'SUBMITTED' CHECK (status IN ('SUBMITTED','SELECTED','NOT_SELECTED')),
    revision        INT           NOT NULL DEFAULT 1,
    version         BIGINT        NOT NULL DEFAULT 0,
    created_at      TIMESTAMPTZ   NOT NULL DEFAULT now(),
    updated_at      TIMESTAMPTZ   NOT NULL DEFAULT now(),
    UNIQUE (rfq_id, supplier_id)
);
CREATE INDEX idx_quotations_supplier ON quotations(supplier_id);

CREATE TABLE quotation_items (
    id           BIGSERIAL PRIMARY KEY,
    quotation_id BIGINT        NOT NULL REFERENCES quotations(id) ON DELETE CASCADE,
    rfq_item_id  BIGINT        NOT NULL REFERENCES rfq_items(id),
    unit_price   NUMERIC(14,2) NOT NULL CHECK (unit_price > 0)
);
CREATE INDEX idx_qitems_quote ON quotation_items(quotation_id);

CREATE SEQUENCE po_number_seq START 1;

CREATE TABLE purchase_orders (
    id                     BIGSERIAL PRIMARY KEY,
    po_number              VARCHAR(30)   NOT NULL UNIQUE,
    quotation_id           BIGINT        NOT NULL REFERENCES quotations(id),
    supplier_id            BIGINT        NOT NULL REFERENCES suppliers(id),
    status                 VARCHAR(30)   NOT NULL CHECK (status IN ('DRAFT','PENDING_APPROVAL','APPROVED','REJECTED','SENT_TO_SUPPLIER','PARTIALLY_DELIVERED','COMPLETED','CANCELLED')),
    tax_rate               NUMERIC(5,2)  NOT NULL,
    subtotal               NUMERIC(14,2) NOT NULL,
    total_amount           NUMERIC(14,2) NOT NULL,
    expected_delivery_date DATE,
    completed_at           TIMESTAMPTZ,
    rated                  BOOLEAN       NOT NULL DEFAULT FALSE,
    created_by             BIGINT        NOT NULL REFERENCES users(id),
    version                BIGINT        NOT NULL DEFAULT 0,
    created_at             TIMESTAMPTZ   NOT NULL DEFAULT now(),
    updated_at             TIMESTAMPTZ   NOT NULL DEFAULT now()
);
-- one live PO per quotation
CREATE UNIQUE INDEX uq_po_quotation ON purchase_orders(quotation_id) WHERE status NOT IN ('REJECTED','CANCELLED');
CREATE INDEX idx_po_supplier ON purchase_orders(supplier_id);
CREATE INDEX idx_po_status ON purchase_orders(status);

CREATE TABLE purchase_order_items (
    id                 BIGSERIAL PRIMARY KEY,
    purchase_order_id  BIGINT        NOT NULL REFERENCES purchase_orders(id) ON DELETE CASCADE,
    item_name          VARCHAR(160)  NOT NULL,
    quantity           INT           NOT NULL CHECK (quantity > 0),
    unit_price         NUMERIC(14,2) NOT NULL,
    delivered_quantity INT           NOT NULL DEFAULT 0 CHECK (delivered_quantity >= 0 AND delivered_quantity <= quantity)
);
CREATE INDEX idx_poitems_po ON purchase_order_items(purchase_order_id);

CREATE TABLE invoices (
    id                BIGSERIAL PRIMARY KEY,
    supplier_id       BIGINT       NOT NULL REFERENCES suppliers(id),
    purchase_order_id BIGINT REFERENCES purchase_orders(id),
    invoice_number    VARCHAR(60),
    normalized_number VARCHAR(60),
    supplier_name     VARCHAR(160),
    po_number         VARCHAR(30),
    invoice_date      DATE,
    due_date          DATE,
    subtotal          NUMERIC(14,2),
    tax_amount        NUMERIC(14,2),
    total_amount      NUMERIC(14,2),
    status            VARCHAR(20)  NOT NULL CHECK (status IN ('PENDING_REVIEW','FLAGGED','VALIDATED','APPROVED','REJECTED')),
    extraction_source VARCHAR(20)  NOT NULL CHECK (extraction_source IN ('AI','MANUAL','NONE')),
    file_name         VARCHAR(200) NOT NULL,
    content_type      VARCHAR(80)  NOT NULL,
    storage_key       VARCHAR(120) NOT NULL,
    review_comment    VARCHAR(500),
    reviewed_by       BIGINT REFERENCES users(id),
    reviewed_at       TIMESTAMPTZ,
    uploaded_by       BIGINT       NOT NULL REFERENCES users(id),
    version           BIGINT       NOT NULL DEFAULT 0,
    created_at        TIMESTAMPTZ  NOT NULL DEFAULT now(),
    updated_at        TIMESTAMPTZ  NOT NULL DEFAULT now()
);
-- duplicates may be stored (so they can be flagged) but can never both be approved
CREATE UNIQUE INDEX uq_invoice_approved ON invoices(supplier_id, normalized_number) WHERE status = 'APPROVED';
CREATE INDEX idx_invoice_dup ON invoices(supplier_id, normalized_number);
CREATE INDEX idx_invoice_status ON invoices(status);
CREATE INDEX idx_invoice_po ON invoices(purchase_order_id);

CREATE TABLE invoice_items (
    id          BIGSERIAL PRIMARY KEY,
    invoice_id  BIGINT        NOT NULL REFERENCES invoices(id) ON DELETE CASCADE,
    description VARCHAR(200)  NOT NULL,
    quantity    NUMERIC(12,2) NOT NULL,
    unit_price  NUMERIC(14,2) NOT NULL
);
CREATE INDEX idx_invitems_invoice ON invoice_items(invoice_id);

CREATE TABLE invoice_anomalies (
    id                 BIGSERIAL PRIMARY KEY,
    invoice_id         BIGINT       NOT NULL REFERENCES invoices(id) ON DELETE CASCADE,
    anomaly_type       VARCHAR(40)  NOT NULL,
    severity           VARCHAR(10)  NOT NULL CHECK (severity IN ('LOW','MEDIUM','HIGH')),
    explanation        VARCHAR(500) NOT NULL,
    recommended_action VARCHAR(300) NOT NULL
);
CREATE INDEX idx_anomaly_invoice ON invoice_anomalies(invoice_id);

CREATE TABLE notifications (
    id         BIGSERIAL PRIMARY KEY,
    user_id    BIGINT       NOT NULL REFERENCES users(id) ON DELETE CASCADE,
    title      VARCHAR(160) NOT NULL,
    message    VARCHAR(500) NOT NULL,
    read       BOOLEAN      NOT NULL DEFAULT FALSE,
    created_at TIMESTAMPTZ  NOT NULL DEFAULT now()
);
CREATE INDEX idx_notif_user ON notifications(user_id, read);

CREATE TABLE audit_logs (
    id          BIGSERIAL PRIMARY KEY,
    user_id     BIGINT,
    action      VARCHAR(60) NOT NULL,
    entity_type VARCHAR(40) NOT NULL,
    entity_id   BIGINT,
    details     VARCHAR(1000),
    created_at  TIMESTAMPTZ NOT NULL DEFAULT now()
);
CREATE INDEX idx_audit_entity ON audit_logs(entity_type, entity_id);

-- default two-level workflows
INSERT INTO approval_workflows(name, entity_type, min_amount) VALUES
 ('Standard purchase request', 'PURCHASE_REQUEST', 0),
 ('Standard purchase order',   'PURCHASE_ORDER',   0);
INSERT INTO approval_workflow_steps(workflow_id, step_order, required_role)
SELECT w.id, s.step_order, s.role FROM approval_workflows w
CROSS JOIN (VALUES (1,'PROCUREMENT_MANAGER'), (2,'FINANCE_MANAGER')) AS s(step_order, role);
