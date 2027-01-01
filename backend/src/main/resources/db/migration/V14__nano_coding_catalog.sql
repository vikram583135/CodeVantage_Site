CREATE TABLE coding_problems (
    id UUID PRIMARY KEY,
    created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP
);
CREATE TABLE coding_problem_versions (
    id UUID PRIMARY KEY,
    problem_id UUID NOT NULL REFERENCES coding_problems(id),
    version INTEGER NOT NULL CHECK(version > 0),
    title VARCHAR(160) NOT NULL CHECK(char_length(trim(title)) > 0),
    statement TEXT NOT NULL CHECK(char_length(statement) BETWEEN 1 AND 12000),
    topic VARCHAR(100) NOT NULL CHECK(char_length(trim(topic)) > 0),
    difficulty VARCHAR(10) NOT NULL CHECK(difficulty IN ('EASY','MEDIUM','HARD')),
    input_format TEXT NOT NULL CHECK(char_length(input_format) BETWEEN 1 AND 4000),
    output_format TEXT NOT NULL CHECK(char_length(output_format) BETWEEN 1 AND 4000),
    constraints_text TEXT NOT NULL CHECK(char_length(constraints_text) BETWEEN 1 AND 4000),
    time_limit_ms INTEGER NOT NULL CHECK(time_limit_ms BETWEEN 250 AND 5000),
    memory_limit_mb INTEGER NOT NULL CHECK(memory_limit_mb BETWEEN 64 AND 512),
    status VARCHAR(10) NOT NULL DEFAULT 'DRAFT' CHECK(status IN ('DRAFT','PUBLISHED','ARCHIVED')),
    created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    published_at TIMESTAMPTZ,
    UNIQUE(problem_id,version),
    CHECK((status='DRAFT' AND published_at IS NULL) OR (status IN ('PUBLISHED','ARCHIVED') AND published_at IS NOT NULL))
);
CREATE UNIQUE INDEX coding_one_draft_per_problem ON coding_problem_versions(problem_id) WHERE status='DRAFT';
CREATE UNIQUE INDEX coding_one_published_per_problem ON coding_problem_versions(problem_id) WHERE status='PUBLISHED';
CREATE INDEX coding_published_catalog ON coding_problem_versions(status,difficulty,topic,created_at DESC,id);
CREATE TABLE coding_problem_languages (
    version_id UUID NOT NULL REFERENCES coding_problem_versions(id),
    language VARCHAR(10) NOT NULL CHECK(language IN ('JAVA','PYTHON','CPP')),
    starter_code TEXT NOT NULL CHECK(char_length(starter_code)<=32768),
    PRIMARY KEY(version_id,language)
);
CREATE TABLE coding_test_cases (
    id UUID PRIMARY KEY,
    version_id UUID NOT NULL REFERENCES coding_problem_versions(id),
    position INTEGER NOT NULL CHECK(position BETWEEN 1 AND 40),
    sample BOOLEAN NOT NULL,
    input_text TEXT NOT NULL CHECK(char_length(input_text)<=8192),
    expected_output TEXT NOT NULL CHECK(char_length(expected_output)<=8192),
    UNIQUE(version_id,position)
);
CREATE TABLE coding_drafts (
    student_id UUID NOT NULL REFERENCES accounts(id),
    version_id UUID NOT NULL,
    language VARCHAR(10) NOT NULL,
    source_code TEXT NOT NULL CHECK(char_length(source_code)<=32768),
    updated_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    PRIMARY KEY(student_id,version_id,language),
    FOREIGN KEY(version_id,language) REFERENCES coding_problem_languages(version_id,language)
);
