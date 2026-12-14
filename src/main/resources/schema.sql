CREATE TABLE IF NOT EXISTS students (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    code VARCHAR(16) NOT NULL UNIQUE,
    full_name VARCHAR(80) NOT NULL,
    CHECK (TRIM(full_name) <> '' AND TRIM(code) <> '')
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_as_cs;

CREATE TABLE IF NOT EXISTS study_classes (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    code VARCHAR(16) NOT NULL UNIQUE,
    name VARCHAR(80) NOT NULL,
    grade INT CHECK (grade BETWEEN 1 AND 12),
    one_to_one BOOLEAN NOT NULL DEFAULT FALSE,
    CHECK (TRIM(name) <> '' AND TRIM(code) <> '')
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_as_cs;

CREATE TABLE IF NOT EXISTS enrollments (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    student_id BIGINT NOT NULL,
    study_class_id BIGINT NOT NULL,
    start_date DATE NOT NULL DEFAULT '1970-01-01',
    end_date DATE,
    CHECK (end_date >= start_date),
    CONSTRAINT uq_enrollment UNIQUE (student_id, study_class_id),
    CONSTRAINT fk_enrollments_student_id FOREIGN KEY (student_id) REFERENCES students(id),
    CONSTRAINT fk_enrollments_study_class_id FOREIGN KEY (study_class_id) REFERENCES study_classes(id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_as_cs;

CREATE TABLE IF NOT EXISTS attendance (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    enrollment_id BIGINT NOT NULL,
    lesson_date DATE NOT NULL,
    present BOOLEAN NOT NULL,
    CONSTRAINT uq_attendance UNIQUE (enrollment_id, lesson_date),
    CONSTRAINT fk_attendance_enrollment_id FOREIGN KEY (enrollment_id) REFERENCES enrollments(id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_as_cs;

CREATE TABLE IF NOT EXISTS homework (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    study_class_id BIGINT NOT NULL,
    title VARCHAR(160) NOT NULL CHECK (TRIM(title) <> ''),
    due_date DATE NOT NULL,
    CONSTRAINT fk_homework_study_class_id FOREIGN KEY (study_class_id) REFERENCES study_classes(id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_as_cs;

CREATE TABLE IF NOT EXISTS completions (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    homework_id BIGINT NOT NULL,
    enrollment_id BIGINT NOT NULL,
    CONSTRAINT uq_completion UNIQUE (homework_id, enrollment_id),
    CONSTRAINT fk_completions_homework_id FOREIGN KEY (homework_id) REFERENCES homework(id),
    CONSTRAINT fk_completions_enrollment_id FOREIGN KEY (enrollment_id) REFERENCES enrollments(id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_as_cs;

CREATE TABLE IF NOT EXISTS staff_accounts (
    username VARCHAR(40) PRIMARY KEY,
    display_name VARCHAR(90) NOT NULL,
    password_hash VARCHAR(80) NOT NULL,
    role VARCHAR(16) NOT NULL CHECK (role IN ('ADMIN', 'TEACHER', 'ASSISTANT')),
    enabled BOOLEAN NOT NULL
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_as_cs;

CREATE TABLE IF NOT EXISTS class_staff (
    class_id BIGINT NOT NULL,
    username VARCHAR(40) NOT NULL,
    duty VARCHAR(12) NOT NULL CHECK (duty IN ('LEAD', 'ASSISTANT')),
    PRIMARY KEY (class_id, username),
    CONSTRAINT fk_class_staff_class_id FOREIGN KEY (class_id) REFERENCES study_classes(id),
    CONSTRAINT fk_class_staff_username FOREIGN KEY (username) REFERENCES staff_accounts(username)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_as_cs;

CREATE TABLE IF NOT EXISTS guardians (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    full_name VARCHAR(90) NOT NULL CHECK (TRIM(full_name) <> ''),
    phone VARCHAR(24) NOT NULL,
    email VARCHAR(130) NOT NULL DEFAULT '',
    address VARCHAR(250) NOT NULL DEFAULT ''
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_as_cs;

CREATE TABLE IF NOT EXISTS guardian_students (
    guardian_id BIGINT NOT NULL,
    student_id BIGINT NOT NULL,
    relationship VARCHAR(40) NOT NULL CHECK (TRIM(relationship) <> ''),
    primary_contact BOOLEAN NOT NULL DEFAULT FALSE,
    PRIMARY KEY (guardian_id, student_id),
    CONSTRAINT fk_guardian_students_guardian_id FOREIGN KEY (guardian_id) REFERENCES guardians(id),
    CONSTRAINT fk_guardian_students_student_id FOREIGN KEY (student_id) REFERENCES students(id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_as_cs;

-- A verified Google account has no privileges until a staff administrator approves it.
CREATE TABLE IF NOT EXISTS google_staff_access (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    google_sub VARCHAR(255) CHARACTER SET ascii COLLATE ascii_bin NOT NULL UNIQUE,
    email VARCHAR(254) NOT NULL,
    username VARCHAR(40) NULL UNIQUE,
    requested_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT fk_google_staff_username FOREIGN KEY (username) REFERENCES staff_accounts(username) ON DELETE CASCADE
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_as_cs;
