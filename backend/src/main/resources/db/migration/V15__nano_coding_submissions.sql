CREATE TABLE coding_submission_guard (
 id INTEGER PRIMARY KEY CHECK(id=1)
);
INSERT INTO coding_submission_guard(id) VALUES (1);
CREATE TABLE coding_submissions (
 id UUID PRIMARY KEY,
 student_id UUID NOT NULL REFERENCES accounts(id),
 version_id UUID NOT NULL,
 language VARCHAR(10) NOT NULL,
 runtime_version VARCHAR(100) NOT NULL,
 request_id UUID NOT NULL,
 source_code TEXT NOT NULL CHECK(octet_length(source_code) BETWEEN 1 AND 32768),
 status VARCHAR(32) NOT NULL DEFAULT 'QUEUED' CHECK(status IN (
  'QUEUED','COMPILING','TESTING','ACCEPTED','WRONG_ANSWER','COMPILATION_ERROR','RUNTIME_ERROR',
  'TIME_LIMIT_EXCEEDED','MEMORY_LIMIT_EXCEEDED','OUTPUT_LIMIT_EXCEEDED','SYSTEM_ERROR')),
 total_tests INTEGER NOT NULL CHECK(total_tests BETWEEN 1 AND 40),
 passed_tests INTEGER CHECK(passed_tests BETWEEN 0 AND total_tests),
 runtime_ms BIGINT CHECK(runtime_ms BETWEEN 0 AND 600000),
 memory_kb BIGINT CHECK(memory_kb BETWEEN 0 AND 2097152),
 attempts INTEGER NOT NULL DEFAULT 0 CHECK(attempts BETWEEN 0 AND 3),
 worker_id VARCHAR(80),
 lease_token UUID,
 lease_expires_at TIMESTAMPTZ,
 created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
 updated_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
 FOREIGN KEY(version_id,language) REFERENCES coding_problem_languages(version_id,language),
 UNIQUE(student_id,request_id),
 CHECK ((status IN ('COMPILING','TESTING')) =
        (lease_expires_at IS NOT NULL AND lease_token IS NOT NULL AND worker_id IS NOT NULL)),
 CHECK(status <> 'ACCEPTED' OR (passed_tests IS NOT NULL AND passed_tests=total_tests)),
 CHECK(status NOT IN ('QUEUED','COMPILING','TESTING') OR passed_tests IS NULL)
);
CREATE INDEX coding_submission_student_version ON coding_submissions(student_id,version_id,created_at DESC);
CREATE INDEX coding_submission_student_time ON coding_submissions(student_id,created_at DESC);
CREATE INDEX coding_submission_queue ON coding_submissions(runtime_version,created_at,id) WHERE status='QUEUED';
CREATE INDEX coding_submission_lease ON coding_submissions(lease_expires_at) WHERE status IN ('COMPILING','TESTING');
