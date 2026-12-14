CREATE TABLE IF NOT EXISTS finance_plans (
    enrollment_id BIGINT PRIMARY KEY,
    mode VARCHAR(8) NOT NULL CHECK (mode IN ('COURSE', 'MONTH', 'LESSON')),
    amount BIGINT NOT NULL CHECK (amount BETWEEN 1 AND 999999999999999),
    CONSTRAINT fk_finance_plans_enrollment_id FOREIGN KEY (enrollment_id) REFERENCES enrollments(id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_as_cs;

CREATE TABLE IF NOT EXISTS finance_teacher_rates (
    teacher VARCHAR(100) PRIMARY KEY CHECK (TRIM(teacher) <> ''),
    amount BIGINT NOT NULL CHECK (amount BETWEEN 1 AND 999999999999999)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_as_cs;

-- The delivery callback creates exactly one earning, including for a substitute.
CREATE TABLE IF NOT EXISTS finance_wages (
    lesson_id BIGINT PRIMARY KEY CHECK (lesson_id > 0),
    study_class_id BIGINT NOT NULL,
    teacher VARCHAR(100) NOT NULL,
    earned_on DATE NOT NULL,
    amount BIGINT NOT NULL CHECK (amount BETWEEN 1 AND 999999999999999),
    paid_on DATE,
    CHECK (paid_on >= earned_on),
    CONSTRAINT fk_finance_wages_study_class_id FOREIGN KEY (study_class_id) REFERENCES study_classes(id),
    CONSTRAINT fk_finance_wages_teacher FOREIGN KEY (teacher) REFERENCES finance_teacher_rates(teacher)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_as_cs;

CREATE TABLE IF NOT EXISTS finance_charges (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    enrollment_id BIGINT NOT NULL,
    charged_on DATE NOT NULL,
    mode VARCHAR(8) NOT NULL CHECK (mode IN ('COURSE', 'MONTH', 'LESSON')),
    lesson_id BIGINT UNIQUE,
    amount BIGINT NOT NULL CHECK (amount BETWEEN 1 AND 999999999999999),
    CHECK ((mode = 'LESSON') = (lesson_id IS NOT NULL)),
    billing_key VARCHAR(40) GENERATED ALWAYS AS (CASE mode
        WHEN 'COURSE' THEN 'COURSE'
        WHEN 'MONTH' THEN CONCAT('MONTH:', YEAR(charged_on), '-', MONTH(charged_on))
        WHEN 'LESSON' THEN CONCAT('LESSON:', lesson_id) END),
    UNIQUE (enrollment_id, billing_key),
    CONSTRAINT fk_finance_charges_enrollment_id FOREIGN KEY (enrollment_id) REFERENCES enrollments(id),
    CONSTRAINT fk_finance_charges_lesson_id FOREIGN KEY (lesson_id) REFERENCES finance_wages(lesson_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_as_cs;

CREATE TABLE IF NOT EXISTS finance_receipts (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    charge_id BIGINT NOT NULL,
    INDEX finance_receipts_charge (charge_id),
    request_id CHAR(36) NOT NULL UNIQUE,
    received_on DATE NOT NULL,
    amount BIGINT NOT NULL CHECK (amount BETWEEN 1 AND 999999999999999),
    CONSTRAINT fk_finance_receipts_charge_id FOREIGN KEY (charge_id) REFERENCES finance_charges(id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_as_cs;


CREATE TABLE IF NOT EXISTS finance_expenses (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    request_id CHAR(36) NOT NULL UNIQUE,
    description VARCHAR(200) NOT NULL CHECK (TRIM(description) <> ''),
    incurred_on DATE NOT NULL,
    amount BIGINT NOT NULL CHECK (amount BETWEEN 1 AND 999999999999999),
    paid_on DATE,
    CHECK (paid_on >= incurred_on)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_as_cs;
