CREATE TABLE lesson_completions (
    student_id UUID NOT NULL REFERENCES accounts(id),
    lesson_id UUID NOT NULL REFERENCES learning_lessons(id),
    completed_at TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT CURRENT_TIMESTAMP,
    PRIMARY KEY(student_id,lesson_id)
);
CREATE INDEX lesson_completions_lesson ON lesson_completions(lesson_id);
