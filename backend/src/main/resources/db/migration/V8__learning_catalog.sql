CREATE TABLE learning_tracks (
    id UUID PRIMARY KEY,
    title VARCHAR(160) NOT NULL,
    description VARCHAR(2000) NOT NULL,
    category VARCHAR(80) NOT NULL,
    level VARCHAR(20) NOT NULL CHECK (level IN ('BEGINNER','INTERMEDIATE','ADVANCED')),
    published BOOLEAN NOT NULL DEFAULT FALSE,
    created_at TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT CURRENT_TIMESTAMP
);
CREATE TABLE learning_modules (
    id UUID PRIMARY KEY,
    track_id UUID NOT NULL REFERENCES learning_tracks(id),
    title VARCHAR(160) NOT NULL,
    description VARCHAR(1000),
    position INTEGER NOT NULL CHECK (position > 0),
    UNIQUE(track_id,position)
);
CREATE TABLE learning_lessons (
    id UUID PRIMARY KEY,
    module_id UUID NOT NULL REFERENCES learning_modules(id),
    title VARCHAR(160) NOT NULL,
    body TEXT NOT NULL CHECK (char_length(body) BETWEEN 1 AND 20000),
    position INTEGER NOT NULL CHECK (position > 0),
    UNIQUE(module_id,position)
);
CREATE TABLE student_enrollments (
    student_id UUID NOT NULL REFERENCES accounts(id),
    track_id UUID NOT NULL REFERENCES learning_tracks(id),
    enrolled_at TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT CURRENT_TIMESTAMP,
    PRIMARY KEY(student_id,track_id)
);
CREATE INDEX student_enrollments_track ON student_enrollments(track_id);
