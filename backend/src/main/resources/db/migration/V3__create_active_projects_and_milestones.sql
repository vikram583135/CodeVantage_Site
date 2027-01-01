CREATE TABLE active_projects (
    id UUID PRIMARY KEY,
    request_id UUID NOT NULL UNIQUE REFERENCES project_requests(id),
    owner_id UUID NOT NULL REFERENCES accounts(id),
    title VARCHAR(160) NOT NULL,
    created_at TIMESTAMP WITH TIME ZONE NOT NULL
);
CREATE INDEX active_projects_owner_created ON active_projects(owner_id, created_at DESC);
CREATE TABLE project_milestones (
    id UUID PRIMARY KEY,
    project_id UUID NOT NULL REFERENCES active_projects(id),
    title VARCHAR(160) NOT NULL,
    description VARCHAR(2000),
    target_date DATE,
    status VARCHAR(20) NOT NULL CHECK (status IN ('TODO', 'IN_PROGRESS', 'COMPLETED')),
    update_notes VARCHAR(1000),
    created_at TIMESTAMP WITH TIME ZONE NOT NULL,
    updated_at TIMESTAMP WITH TIME ZONE NOT NULL,
    version BIGINT NOT NULL
);
CREATE INDEX project_milestones_project_created ON project_milestones(project_id, created_at);
