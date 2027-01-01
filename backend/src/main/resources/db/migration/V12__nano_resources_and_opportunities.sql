ALTER TABLE learning_tracks ADD COLUMN archived BOOLEAN NOT NULL DEFAULT FALSE;
CREATE TABLE learning_resources (
    id UUID PRIMARY KEY,
    track_id UUID REFERENCES learning_tracks(id),
    title VARCHAR(160) NOT NULL,
    description VARCHAR(1000),
    url VARCHAR(2000) NOT NULL,
    kind VARCHAR(20) NOT NULL CHECK(kind IN ('ARTICLE','VIDEO','DOCUMENT','REFERENCE')),
    published BOOLEAN NOT NULL DEFAULT FALSE,
    created_at TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT CURRENT_TIMESTAMP
);
CREATE INDEX learning_resources_track ON learning_resources(track_id,created_at DESC);
CREATE TABLE learning_opportunities (
    id UUID PRIMARY KEY,
    title VARCHAR(160) NOT NULL,
    organization VARCHAR(160) NOT NULL,
    description VARCHAR(3000) NOT NULL,
    deadline DATE,
    published BOOLEAN NOT NULL DEFAULT FALSE,
    open BOOLEAN NOT NULL DEFAULT TRUE,
    created_at TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT CURRENT_TIMESTAMP
);
CREATE TABLE opportunity_applications (
    id UUID PRIMARY KEY,
    opportunity_id UUID NOT NULL REFERENCES learning_opportunities(id),
    student_id UUID NOT NULL REFERENCES accounts(id),
    statement VARCHAR(2000) NOT NULL,
    status VARCHAR(20) NOT NULL CHECK(status IN ('SUBMITTED','UNDER_REVIEW','ACCEPTED','DECLINED')),
    feedback VARCHAR(1000),
    created_at TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT CURRENT_TIMESTAMP,
    UNIQUE(opportunity_id,student_id)
);
CREATE INDEX opportunity_application_student ON opportunity_applications(student_id,created_at DESC);
