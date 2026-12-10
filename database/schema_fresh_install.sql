-- PROPOSED FRESH-INSTALL SCHEMA ONLY
-- Apply only to a newly created, empty MySQL database.
-- Do not run against an existing project database.
-- Requires MySQL 8.0.16+ for enforced CHECK constraints.
-- This file creates tables only; it does not create/select a database or insert records.

CREATE TABLE students (
    student_id INT NOT NULL AUTO_INCREMENT,
    full_name VARCHAR(100) NOT NULL,
    email VARCHAR(100) NOT NULL,
    password VARCHAR(255) NOT NULL,
    degree VARCHAR(255) NULL,
    graduation_year INT NOT NULL DEFAULT 0,
    CONSTRAINT pk_students PRIMARY KEY (student_id),
    CONSTRAINT uq_students_email UNIQUE (email)
) ENGINE=InnoDB
  DEFAULT CHARACTER SET utf8mb4
  COLLATE utf8mb4_unicode_ci;

CREATE TABLE jobs (
    job_id INT NOT NULL AUTO_INCREMENT,
    company_name VARCHAR(100) NOT NULL,
    job_role VARCHAR(100) NOT NULL,
    job_description TEXT NULL,
    required_skills TEXT NULL,
    location VARCHAR(100) NULL,
    job_type VARCHAR(50) NULL,
    minimum_cgpa DECIMAL(3, 2) NULL,
    application_link VARCHAR(500) NULL,
    created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT pk_jobs PRIMARY KEY (job_id),
    CONSTRAINT chk_jobs_job_type
        CHECK (job_type IS NULL OR job_type IN ('IT', 'Core')),
    CONSTRAINT chk_jobs_minimum_cgpa
        CHECK (minimum_cgpa IS NULL OR minimum_cgpa BETWEEN 0.00 AND 9.99),
    INDEX idx_jobs_job_type (job_type)
) ENGINE=InnoDB
  DEFAULT CHARACTER SET utf8mb4
  COLLATE utf8mb4_unicode_ci;

CREATE TABLE resumes (
    resume_id INT NOT NULL AUTO_INCREMENT,
    student_id INT NOT NULL,
    file_name VARCHAR(255) NOT NULL,
    extracted_text LONGTEXT NULL,
    resume_score DECIMAL(5, 2) NULL,
    uploaded_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT pk_resumes PRIMARY KEY (resume_id),
    INDEX idx_resumes_student_uploaded (student_id, uploaded_at, resume_id),
    CONSTRAINT fk_resumes_student
        FOREIGN KEY (student_id) REFERENCES students (student_id)
        ON UPDATE RESTRICT ON DELETE RESTRICT
) ENGINE=InnoDB
  DEFAULT CHARACTER SET utf8mb4
  COLLATE utf8mb4_unicode_ci;

CREATE TABLE applications (
    application_id INT NOT NULL AUTO_INCREMENT,
    student_id INT NOT NULL,
    job_id INT NOT NULL,
    applied_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    application_status VARCHAR(50) NOT NULL,
    CONSTRAINT pk_applications PRIMARY KEY (application_id),
    CONSTRAINT uq_applications_student_job UNIQUE (student_id, job_id),
    INDEX idx_applications_job (job_id),
    INDEX idx_applications_student_date (student_id, applied_at, application_id),
    INDEX idx_applications_student_status_date
        (student_id, application_status, applied_at, application_id),
    CONSTRAINT fk_applications_student
        FOREIGN KEY (student_id) REFERENCES students (student_id)
        ON UPDATE RESTRICT ON DELETE RESTRICT,
    CONSTRAINT fk_applications_job
        FOREIGN KEY (job_id) REFERENCES jobs (job_id)
        ON UPDATE RESTRICT ON DELETE RESTRICT,
    CONSTRAINT chk_applications_status
        CHECK (application_status IN ('Applied', 'Shortlisted', 'Interview', 'Selected', 'Rejected'))
) ENGINE=InnoDB
  DEFAULT CHARACTER SET utf8mb4
  COLLATE utf8mb4_unicode_ci;
