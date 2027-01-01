CREATE TABLE learning_quizzes (
    id UUID PRIMARY KEY,
    track_id UUID NOT NULL REFERENCES learning_tracks(id),
    title VARCHAR(160) NOT NULL,
    pass_percent INTEGER NOT NULL CHECK (pass_percent BETWEEN 1 AND 100),
    published BOOLEAN NOT NULL DEFAULT FALSE,
    created_at TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT CURRENT_TIMESTAMP
);
CREATE INDEX learning_quizzes_track ON learning_quizzes(track_id,created_at);
CREATE TABLE quiz_questions (
    id UUID PRIMARY KEY,
    quiz_id UUID NOT NULL REFERENCES learning_quizzes(id),
    prompt VARCHAR(2000) NOT NULL,
    option_a VARCHAR(300) NOT NULL,
    option_b VARCHAR(300) NOT NULL,
    option_c VARCHAR(300) NOT NULL,
    option_d VARCHAR(300) NOT NULL,
    correct_index INTEGER NOT NULL CHECK (correct_index BETWEEN 0 AND 3),
    position INTEGER NOT NULL CHECK (position BETWEEN 1 AND 50),
    UNIQUE(quiz_id,position)
);
CREATE TABLE quiz_attempts (
    id UUID PRIMARY KEY,
    student_id UUID NOT NULL REFERENCES accounts(id),
    quiz_id UUID NOT NULL REFERENCES learning_quizzes(id),
    submission_id UUID NOT NULL,
    correct_count INTEGER NOT NULL CHECK(correct_count >= 0),
    total_count INTEGER NOT NULL CHECK(total_count > 0 AND correct_count <= total_count),
    score_percent INTEGER NOT NULL CHECK(score_percent BETWEEN 0 AND 100),
    passed BOOLEAN NOT NULL,
    submitted_at TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT CURRENT_TIMESTAMP,
    UNIQUE(student_id,quiz_id,submission_id)
);
CREATE INDEX quiz_attempt_student_quiz ON quiz_attempts(student_id,quiz_id,submitted_at DESC);
CREATE TABLE quiz_attempt_answers (
    attempt_id UUID NOT NULL REFERENCES quiz_attempts(id),
    question_id UUID NOT NULL REFERENCES quiz_questions(id),
    selected_index INTEGER NOT NULL CHECK(selected_index BETWEEN 0 AND 3),
    PRIMARY KEY(attempt_id,question_id)
);
