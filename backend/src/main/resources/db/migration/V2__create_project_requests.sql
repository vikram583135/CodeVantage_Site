CREATE TABLE project_requests (
    id UUID PRIMARY KEY,
    owner_id UUID NOT NULL REFERENCES accounts(id),
    title VARCHAR(160) NOT NULL,
    description VARCHAR(4000) NOT NULL,
    budget_inr BIGINT CHECK (budget_inr IS NULL OR budget_inr > 0),
    target_date DATE,
    status VARCHAR(20) NOT NULL CHECK (status IN ('SUBMITTED', 'UNDER_REVIEW', 'ACCEPTED', 'DECLINED')),
    review_notes VARCHAR(1000),
    created_at TIMESTAMP WITH TIME ZONE NOT NULL,
    updated_at TIMESTAMP WITH TIME ZONE NOT NULL,
    version BIGINT NOT NULL
);
CREATE INDEX project_requests_owner_created ON project_requests(owner_id, created_at DESC);
CREATE INDEX project_requests_created ON project_requests(created_at DESC);
