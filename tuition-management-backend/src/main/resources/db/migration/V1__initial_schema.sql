CREATE TABLE school_classes (
    id BIGINT NOT NULL AUTO_INCREMENT,
    created_at TIMESTAMP(6) NOT NULL,
    updated_at TIMESTAMP(6) NOT NULL,
    version BIGINT NOT NULL DEFAULT 0,
    class_level VARCHAR(20) NOT NULL,
    display_name VARCHAR(80) NOT NULL,
    PRIMARY KEY (id),
    CONSTRAINT uk_school_classes_class_level UNIQUE (class_level)
);

CREATE TABLE users (
    id BIGINT NOT NULL AUTO_INCREMENT,
    created_at TIMESTAMP(6) NOT NULL,
    updated_at TIMESTAMP(6) NOT NULL,
    version BIGINT NOT NULL DEFAULT 0,
    full_name VARCHAR(120) NOT NULL,
    email VARCHAR(180) NOT NULL,
    password_hash VARCHAR(255) NOT NULL,
    role VARCHAR(30) NOT NULL,
    school_class_id BIGINT NULL,
    roll_number VARCHAR(40) NULL,
    guardian_phone VARCHAR(40) NULL,
    subject VARCHAR(120) NULL,
    is_enabled BOOLEAN NOT NULL DEFAULT TRUE,
    PRIMARY KEY (id),
    CONSTRAINT uk_users_email UNIQUE (email),
    CONSTRAINT fk_users_school_class FOREIGN KEY (school_class_id) REFERENCES school_classes (id)
);

CREATE INDEX idx_users_role_enabled_class ON users (role, is_enabled, school_class_id, full_name);
CREATE INDEX idx_users_role_enabled_name ON users (role, is_enabled, full_name);

CREATE TABLE submissions (
    id BIGINT NOT NULL AUTO_INCREMENT,
    created_at TIMESTAMP(6) NOT NULL,
    updated_at TIMESTAMP(6) NOT NULL,
    version BIGINT NOT NULL DEFAULT 0,
    student_id BIGINT NOT NULL,
    school_class_id BIGINT NOT NULL,
    submission_type VARCHAR(30) NOT NULL,
    status VARCHAR(30) NOT NULL,
    title VARCHAR(180) NOT NULL,
    file_url VARCHAR(2048) NOT NULL,
    file_id VARCHAR(255) NULL,
    original_filename VARCHAR(255) NULL,
    content_type VARCHAR(120) NULL,
    file_size_bytes BIGINT NULL,
    grade VARCHAR(20) NULL,
    submitted_at TIMESTAMP(6) NOT NULL,
    reviewed_at TIMESTAMP(6) NULL,
    used_at TIMESTAMP(6) NULL,
    deleted_at TIMESTAMP(6) NULL,
    PRIMARY KEY (id),
    CONSTRAINT fk_submissions_student FOREIGN KEY (student_id) REFERENCES users (id),
    CONSTRAINT fk_submissions_school_class FOREIGN KEY (school_class_id) REFERENCES school_classes (id)
);

CREATE INDEX idx_submissions_deleted_class_type_submitted ON submissions (deleted_at, school_class_id, submission_type, submitted_at);
CREATE INDEX idx_submissions_student_deleted_submitted ON submissions (student_id, deleted_at, submitted_at);
CREATE INDEX idx_submissions_student_grade_reviewed ON submissions (student_id, deleted_at, grade, reviewed_at);
CREATE INDEX idx_submissions_status_type ON submissions (deleted_at, status, submission_type);

CREATE TABLE remarks (
    id BIGINT NOT NULL AUTO_INCREMENT,
    created_at TIMESTAMP(6) NOT NULL,
    updated_at TIMESTAMP(6) NOT NULL,
    version BIGINT NOT NULL DEFAULT 0,
    submission_id BIGINT NOT NULL,
    teacher_id BIGINT NOT NULL,
    message VARCHAR(1000) NOT NULL,
    PRIMARY KEY (id),
    CONSTRAINT fk_remarks_submission FOREIGN KEY (submission_id) REFERENCES submissions (id),
    CONSTRAINT fk_remarks_teacher FOREIGN KEY (teacher_id) REFERENCES users (id)
);

CREATE INDEX idx_remarks_submission_created ON remarks (submission_id, created_at);
CREATE INDEX idx_remarks_teacher ON remarks (teacher_id);

CREATE TABLE teacher_response_files (
    id BIGINT NOT NULL AUTO_INCREMENT,
    created_at TIMESTAMP(6) NOT NULL,
    updated_at TIMESTAMP(6) NOT NULL,
    version BIGINT NOT NULL DEFAULT 0,
    submission_id BIGINT NOT NULL,
    teacher_id BIGINT NOT NULL,
    original_filename VARCHAR(255) NOT NULL,
    file_url VARCHAR(2048) NOT NULL,
    file_id VARCHAR(255) NULL,
    content_type VARCHAR(120) NULL,
    file_size_bytes BIGINT NULL,
    PRIMARY KEY (id),
    CONSTRAINT fk_teacher_response_files_submission FOREIGN KEY (submission_id) REFERENCES submissions (id),
    CONSTRAINT fk_teacher_response_files_teacher FOREIGN KEY (teacher_id) REFERENCES users (id)
);

CREATE INDEX idx_response_files_submission ON teacher_response_files (submission_id);
CREATE INDEX idx_response_files_teacher ON teacher_response_files (teacher_id);

INSERT INTO school_classes (created_at, updated_at, version, class_level, display_name)
VALUES (CURRENT_TIMESTAMP(6), CURRENT_TIMESTAMP(6), 0, 'CLASS_9', 'Class 9');

INSERT INTO school_classes (created_at, updated_at, version, class_level, display_name)
VALUES (CURRENT_TIMESTAMP(6), CURRENT_TIMESTAMP(6), 0, 'CLASS_10', 'Class 10');
