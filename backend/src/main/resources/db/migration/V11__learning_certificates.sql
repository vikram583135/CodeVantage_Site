CREATE TABLE learning_certificates (
    id UUID PRIMARY KEY,
    student_id UUID NOT NULL REFERENCES accounts(id),
    track_id UUID NOT NULL REFERENCES learning_tracks(id),
    code VARCHAR(40) NOT NULL UNIQUE,
    student_name VARCHAR(120) NOT NULL,
    track_title VARCHAR(160) NOT NULL,
    completed_lessons INTEGER NOT NULL CHECK(completed_lessons > 0),
    passed_assessments INTEGER NOT NULL CHECK(passed_assessments > 0),
    issued_at TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT CURRENT_TIMESTAMP,
    public_consent_at TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT CURRENT_TIMESTAMP,
    revoked_at TIMESTAMP WITH TIME ZONE,
    revocation_reason VARCHAR(500),
    revoked_by UUID REFERENCES accounts(id),
    UNIQUE(student_id,track_id)
);
CREATE INDEX certificates_student_issued ON learning_certificates(student_id,issued_at DESC);
