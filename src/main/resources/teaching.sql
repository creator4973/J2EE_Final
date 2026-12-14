CREATE TABLE IF NOT EXISTS teaching_lessons (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    class_id BIGINT NOT NULL,
    lesson_date DATE NOT NULL,
    start_time TIME NOT NULL,
    teacher VARCHAR(128) NOT NULL,
    status VARCHAR(12) NOT NULL DEFAULT 'SCHEDULED'
        CHECK (status IN ('SCHEDULED', 'CANCELLED', 'COMPLETED')),
    cover_reason VARCHAR(300),
    cover_role VARCHAR(12) CHECK (cover_role IN ('SUBSTITUTE', 'ASSISTANT', 'REJECTED')),
    cover_username VARCHAR(128),
    actual_teacher VARCHAR(128),
    UNIQUE (class_id, lesson_date, start_time),
    CHECK ((status = 'COMPLETED') = (actual_teacher IS NOT NULL)),
    CONSTRAINT fk_teaching_lessons_class_id FOREIGN KEY (class_id) REFERENCES study_classes(id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_as_cs;

CREATE TABLE IF NOT EXISTS teaching_attendance (
    lesson_id BIGINT NOT NULL,
    enrollment_id BIGINT NOT NULL,
    mark VARCHAR(12) NOT NULL CHECK (mark IN ('PRESENT', 'LATE', 'ABSENT', 'PENDING', 'EXCUSED', 'REJECTED')),
    leave_reason VARCHAR(300),
    leave_guardian_id BIGINT,
    leave_recorded_by VARCHAR(40),
    PRIMARY KEY (lesson_id, enrollment_id),
    CONSTRAINT fk_teaching_attendance_lesson_id FOREIGN KEY (lesson_id) REFERENCES teaching_lessons(id),
    CONSTRAINT fk_teaching_attendance_enrollment_id FOREIGN KEY (enrollment_id) REFERENCES enrollments(id),
    CONSTRAINT fk_teaching_attendance_leave_guardian_id FOREIGN KEY (leave_guardian_id) REFERENCES guardians(id),
    CONSTRAINT fk_teaching_attendance_leave_recorded_by FOREIGN KEY (leave_recorded_by) REFERENCES staff_accounts(username)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_as_cs;

CREATE TABLE IF NOT EXISTS teaching_homework (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    lesson_id BIGINT NOT NULL,
    title VARCHAR(160) NOT NULL CHECK (TRIM(title) <> ''),
    due_date DATE NOT NULL,
    CONSTRAINT fk_teaching_homework_lesson_id FOREIGN KEY (lesson_id) REFERENCES teaching_lessons(id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_as_cs;

CREATE TABLE IF NOT EXISTS teaching_done (
    homework_id BIGINT NOT NULL,
    enrollment_id BIGINT NOT NULL,
    PRIMARY KEY (homework_id, enrollment_id),
    CONSTRAINT fk_teaching_done_homework_id FOREIGN KEY (homework_id) REFERENCES teaching_homework(id),
    CONSTRAINT fk_teaching_done_enrollment_id FOREIGN KEY (enrollment_id) REFERENCES enrollments(id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_as_cs;
