CREATE TABLE project_invoices (
    id UUID PRIMARY KEY,
    project_id UUID NOT NULL REFERENCES active_projects(id),
    owner_id UUID NOT NULL REFERENCES accounts(id),
    invoice_number VARCHAR(40) NOT NULL UNIQUE,
    description VARCHAR(2000) NOT NULL,
    amount NUMERIC(12,2) NOT NULL CHECK (amount > 0),
    paid_amount NUMERIC(12,2) NOT NULL CHECK (paid_amount >= 0 AND paid_amount <= amount),
    due_date DATE NOT NULL,
    issued BOOLEAN NOT NULL,
    created_at TIMESTAMP WITH TIME ZONE NOT NULL
);
CREATE INDEX project_invoices_owner_created ON project_invoices(owner_id, created_at DESC);
CREATE TABLE invoice_payments (
    id UUID PRIMARY KEY,
    invoice_id UUID NOT NULL REFERENCES project_invoices(id),
    recorded_by UUID NOT NULL REFERENCES accounts(id),
    amount NUMERIC(12,2) NOT NULL CHECK (amount > 0),
    method VARCHAR(20) NOT NULL CHECK (method IN ('UPI','BANK_TRANSFER','CASH','OTHER')),
    payment_date DATE NOT NULL,
    reference VARCHAR(120) NOT NULL,
    created_at TIMESTAMP WITH TIME ZONE NOT NULL,
    UNIQUE(invoice_id, reference)
);
CREATE INDEX invoice_payments_invoice_created ON invoice_payments(invoice_id, created_at);
