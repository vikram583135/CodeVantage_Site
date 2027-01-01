ALTER TABLE learning_lessons ADD COLUMN format VARCHAR(10) NOT NULL DEFAULT 'TEXT'
  CHECK (format IN ('TEXT','ARTICLE','VIDEO'));
ALTER TABLE learning_lessons ADD COLUMN video_url VARCHAR(2048);
ALTER TABLE learning_lessons ADD COLUMN duration_seconds INTEGER;
ALTER TABLE learning_lessons ADD CONSTRAINT lesson_media CHECK (
  (format='VIDEO' AND video_url IS NOT NULL AND duration_seconds BETWEEN 1 AND 14400)
  OR (format<>'VIDEO' AND video_url IS NULL AND duration_seconds IS NULL)
);
CREATE TABLE lesson_engagement (
 student_id UUID NOT NULL REFERENCES accounts(id),
 lesson_id UUID NOT NULL REFERENCES learning_lessons(id),
 seconds INTEGER NOT NULL DEFAULT 0 CHECK(seconds>=0),
 last_signal TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
 PRIMARY KEY(student_id,lesson_id)
);
CREATE TABLE nano_activity (
 student_id UUID NOT NULL REFERENCES accounts(id),
 kind VARCHAR(16) NOT NULL CHECK(kind IN ('LESSON','ARTICLE','VIDEO','QUIZ','CODING')),
 source_id UUID NOT NULL,
 occurred_at TIMESTAMPTZ NOT NULL,
 PRIMARY KEY(student_id,kind,source_id)
);
CREATE INDEX nano_activity_student_time ON nano_activity(student_id,occurred_at);
INSERT INTO nano_activity SELECT student_id,'LESSON',lesson_id,completed_at FROM lesson_completions;
INSERT INTO nano_activity SELECT student_id,'QUIZ',id,submitted_at FROM quiz_attempts;
CREATE FUNCTION record_lesson_activity() RETURNS trigger LANGUAGE plpgsql AS $$
BEGIN
 INSERT INTO nano_activity(student_id,kind,source_id,occurred_at)
 SELECT NEW.student_id,CASE format WHEN 'ARTICLE' THEN 'ARTICLE' WHEN 'VIDEO' THEN 'VIDEO' ELSE 'LESSON' END,NEW.lesson_id,NEW.completed_at
 FROM learning_lessons WHERE id=NEW.lesson_id ON CONFLICT DO NOTHING;
 RETURN NEW;
END $$;
CREATE TRIGGER lesson_activity AFTER INSERT ON lesson_completions FOR EACH ROW EXECUTE FUNCTION record_lesson_activity();
CREATE FUNCTION record_quiz_activity() RETURNS trigger LANGUAGE plpgsql AS $$
BEGIN
 INSERT INTO nano_activity VALUES(NEW.student_id,'QUIZ',NEW.id,NEW.submitted_at) ON CONFLICT DO NOTHING;
 RETURN NEW;
END $$;
CREATE TRIGGER quiz_activity AFTER INSERT ON quiz_attempts FOR EACH ROW EXECUTE FUNCTION record_quiz_activity();
ALTER TABLE accounts ADD COLUMN learning_timezone VARCHAR(64) NOT NULL DEFAULT 'Asia/Kolkata';
