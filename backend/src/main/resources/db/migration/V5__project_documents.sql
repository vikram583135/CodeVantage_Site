CREATE TABLE project_document_series (
    id UUID PRIMARY KEY,
    project_id UUID NOT NULL REFERENCES active_projects(id),
    owner_id UUID NOT NULL REFERENCES accounts(id),
    title VARCHAR(160) NOT NULL,
    kind VARCHAR(20) NOT NULL CHECK (kind IN ('CONTRACT','DELIVERABLE')),
    created_at TIMESTAMP WITH TIME ZONE NOT NULL
);
CREATE INDEX document_series_owner ON project_document_series(owner_id,created_at DESC);
CREATE TABLE project_document_versions (
    id UUID PRIMARY KEY,
    series_id UUID NOT NULL REFERENCES project_document_series(id),
    revision INTEGER NOT NULL CHECK (revision > 0),
    filename VARCHAR(180) NOT NULL,
    media_type VARCHAR(50) NOT NULL,
    size_bytes BIGINT NOT NULL CHECK (size_bytes > 0 AND size_bytes <= 5242880),
    sha256 VARCHAR(64) NOT NULL,
    uploaded_by UUID NOT NULL REFERENCES accounts(id),
    uploaded_at TIMESTAMP WITH TIME ZONE NOT NULL,
    acknowledged_at TIMESTAMP WITH TIME ZONE,
    feedback VARCHAR(1000),
    UNIQUE(series_id,revision)
);
CREATE TABLE project_document_files (
    version_id UUID PRIMARY KEY REFERENCES project_document_versions(id),
    content BYTEA NOT NULL
);
