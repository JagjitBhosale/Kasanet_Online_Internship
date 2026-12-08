-- =============================================================================
-- Migration: V006__add_test_series_schema.sql
-- Purpose: Add certification test-series banks, attempts, and immutable snapshots.
-- Target: MySQL 5.7.8+ / 8.0+
-- Safety: Additive only. Existing legacy test tables and records are untouched.
-- =============================================================================

-- The legacy tables in onlineinternship.sql do not represent certification
-- series, typed questions, attempts, deadlines, or preserved question snapshots.
-- Keep this schema separate rather than reinterpreting legacy data.

CREATE TABLE IF NOT EXISTS `test_series` (
    `id` INT(11) NOT NULL AUTO_INCREMENT,
    `code` VARCHAR(50) NOT NULL,
    `title` VARCHAR(255) NOT NULL,
    `short_name` VARCHAR(100) NOT NULL,
    `description` TEXT NULL,
    `passing_percentage` DECIMAL(5,2) NOT NULL DEFAULT 70.00,
    `questions_per_exam` INT(11) NOT NULL DEFAULT 40
        COMMENT 'Configured exam question count; also determines duration in minutes',
    `is_published` TINYINT(1) NOT NULL DEFAULT 0,
    `created_at` TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    `updated_at` TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    PRIMARY KEY (`id`),
    UNIQUE KEY `uk_test_series_code` (`code`),
    KEY `idx_test_series_published` (`is_published`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE TABLE IF NOT EXISTS `test_questions` (
    `id` INT(11) NOT NULL AUTO_INCREMENT,
    `test_series_id` INT(11) NOT NULL,
    `question_type` VARCHAR(32) NOT NULL
        COMMENT 'SINGLE_MCQ, MULTI_MCQ, YES_NO, MATCH, DROPDOWN, or IMAGE_BASED',
    `question_text` LONGTEXT NOT NULL,
    `question_data` JSON NOT NULL
        COMMENT 'Display payload: options, match rows, dropdown blanks, and/or media asset IDs; never answer keys',
    `points` DECIMAL(7,2) NOT NULL DEFAULT 1.00,
    `is_active` TINYINT(1) NOT NULL DEFAULT 1,
    `created_at` TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    `updated_at` TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    PRIMARY KEY (`id`),
    KEY `idx_test_questions_series_active` (`test_series_id`, `is_active`),
    KEY `idx_test_questions_series_type` (`test_series_id`, `question_type`),
    CONSTRAINT `fk_test_questions_series`
        FOREIGN KEY (`test_series_id`) REFERENCES `test_series` (`id`)
        ON DELETE RESTRICT ON UPDATE CASCADE
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

-- Media keys point to immutable application-managed assets. Attempt references
-- prevent an asset from being removed while a completed question snapshot uses it.
CREATE TABLE IF NOT EXISTS `test_media_assets` (
    `id` BIGINT(20) UNSIGNED NOT NULL AUTO_INCREMENT,
    `storage_key` VARCHAR(191) NOT NULL,
    `media_type` VARCHAR(100) NOT NULL,
    `byte_size` BIGINT(20) UNSIGNED NOT NULL,
    `sha256` CHAR(64) CHARACTER SET ascii COLLATE ascii_bin NOT NULL,
    `created_at` TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    PRIMARY KEY (`id`),
    UNIQUE KEY `uk_test_media_storage_key` (`storage_key`),
    KEY `idx_test_media_sha256` (`sha256`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE TABLE IF NOT EXISTS `test_question_media` (
    `question_id` INT(11) NOT NULL,
    `media_role` VARCHAR(32) NOT NULL,
    `display_order` SMALLINT(5) UNSIGNED NOT NULL DEFAULT 1,
    `media_asset_id` BIGINT(20) UNSIGNED NOT NULL,
    PRIMARY KEY (`question_id`, `media_role`, `display_order`),
    KEY `idx_test_question_media_asset` (`media_asset_id`),
    CONSTRAINT `fk_test_question_media_question`
        FOREIGN KEY (`question_id`) REFERENCES `test_questions` (`id`)
        ON DELETE CASCADE ON UPDATE CASCADE,
    CONSTRAINT `fk_test_question_media_asset`
        FOREIGN KEY (`media_asset_id`) REFERENCES `test_media_assets` (`id`)
        ON DELETE RESTRICT ON UPDATE CASCADE
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

-- Correct responses are isolated from the question payload and from the runner
-- snapshots returned to students. IMAGE_BASED uses media asset references plus a
-- responseType and display payload for one of the supported response patterns.
CREATE TABLE IF NOT EXISTS `test_question_answer_keys` (
    `question_id` INT(11) NOT NULL,
    `answer_key` JSON NOT NULL
        COMMENT 'Server-only grading data; type-specific correct response structure',
    `updated_at` TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    PRIMARY KEY (`question_id`),
    CONSTRAINT `fk_test_question_answer_keys_question`
        FOREIGN KEY (`question_id`) REFERENCES `test_questions` (`id`)
        ON DELETE CASCADE ON UPDATE CASCADE
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE TABLE IF NOT EXISTS `test_attempts` (
    `id` BIGINT(20) UNSIGNED NOT NULL AUTO_INCREMENT,
    `student_id` INT(11) NOT NULL,
    `test_series_id` INT(11) NOT NULL,
    `student_name_snapshot` VARCHAR(255) NOT NULL,
    `student_email_snapshot` VARCHAR(255) NOT NULL,
    `college_name_snapshot` VARCHAR(255) DEFAULT NULL,
    `total_questions` INT(11) NOT NULL DEFAULT 40,
    `questions_attempted` INT(11) NOT NULL DEFAULT 0,
    `questions_unanswered` INT(11) NOT NULL DEFAULT 40,
    `correct_answers` INT(11) NOT NULL DEFAULT 0,
    `incorrect_answers` INT(11) NOT NULL DEFAULT 0,
    `total_marks` DECIMAL(9,2) NOT NULL DEFAULT 0.00,
    `max_marks` DECIMAL(9,2) NOT NULL DEFAULT 40.00,
    `passing_percentage_snapshot` DECIMAL(5,2) NOT NULL,
    `percentage` DECIMAL(5,2) NOT NULL DEFAULT 0.00,
    `result_status` VARCHAR(10) DEFAULT NULL,
    `status` VARCHAR(20) NOT NULL DEFAULT 'IN_PROGRESS'
        COMMENT 'IN_PROGRESS, SUBMITTED, or TIMED_OUT',
    `duration_seconds` INT(11) NOT NULL DEFAULT 2400
        COMMENT 'Per-attempt duration snapshot; application sets 60 seconds per configured question',
    `started_at` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP
        COMMENT 'Database-server start time; set once',
    `deadline_at` DATETIME NOT NULL
        COMMENT 'Immutable database-server deadline; start plus the saved attempt duration',
    `submitted_at` DATETIME DEFAULT NULL
        COMMENT 'Final timestamp for manual or timed submission',
    PRIMARY KEY (`id`),
    KEY `idx_test_attempt_student_status_deadline` (`student_id`, `status`, `deadline_at`),
    KEY `idx_test_attempt_deadline_status` (`deadline_at`, `status`),
    KEY `idx_test_attempt_series_submitted` (`test_series_id`, `status`, `submitted_at`),
    CONSTRAINT `fk_test_attempt_student`
        FOREIGN KEY (`student_id`) REFERENCES `student` (`id`)
        ON DELETE RESTRICT ON UPDATE CASCADE,
    CONSTRAINT `fk_test_attempt_series`
        FOREIGN KEY (`test_series_id`) REFERENCES `test_series` (`id`)
        ON DELETE RESTRICT ON UPDATE CASCADE
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE TABLE IF NOT EXISTS `test_attempt_questions` (
    `id` BIGINT(20) UNSIGNED NOT NULL AUTO_INCREMENT,
    `attempt_id` BIGINT(20) UNSIGNED NOT NULL,
    `question_id` INT(11) DEFAULT NULL,
    `question_order` INT(11) NOT NULL,
    `question_type_snapshot` VARCHAR(32) NOT NULL,
    `question_text_snapshot` LONGTEXT NOT NULL,
    `question_data_snapshot` JSON NOT NULL,
    `response_snapshot` JSON DEFAULT NULL,
    `marked_for_review` TINYINT(1) NOT NULL DEFAULT 0,
    `is_correct` TINYINT(1) DEFAULT NULL,
    `earned_marks` DECIMAL(9,2) NOT NULL DEFAULT 0.00,
    PRIMARY KEY (`id`),
    UNIQUE KEY `uk_test_attempt_question_order` (`attempt_id`, `question_order`),
    KEY `idx_test_attempt_questions_question` (`question_id`),
    CONSTRAINT `fk_test_attempt_questions_attempt`
        FOREIGN KEY (`attempt_id`) REFERENCES `test_attempts` (`id`)
        ON DELETE CASCADE ON UPDATE CASCADE,
    CONSTRAINT `fk_test_attempt_questions_question`
        FOREIGN KEY (`question_id`) REFERENCES `test_questions` (`id`)
        ON DELETE SET NULL ON UPDATE CASCADE
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE TABLE IF NOT EXISTS `test_attempt_question_media` (
    `attempt_question_id` BIGINT(20) UNSIGNED NOT NULL,
    `media_role` VARCHAR(32) NOT NULL,
    `display_order` SMALLINT(5) UNSIGNED NOT NULL DEFAULT 1,
    `media_asset_id` BIGINT(20) UNSIGNED NOT NULL,
    PRIMARY KEY (`attempt_question_id`, `media_role`, `display_order`),
    KEY `idx_test_attempt_question_media_asset` (`media_asset_id`),
    CONSTRAINT `fk_test_attempt_question_media_question`
        FOREIGN KEY (`attempt_question_id`) REFERENCES `test_attempt_questions` (`id`)
        ON DELETE CASCADE ON UPDATE CASCADE,
    CONSTRAINT `fk_test_attempt_question_media_asset`
        FOREIGN KEY (`media_asset_id`) REFERENCES `test_media_assets` (`id`)
        ON DELETE RESTRICT ON UPDATE CASCADE
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

-- Preserve the grading key independently from the student-visible question and
-- response snapshot. Bank edits/deletes cannot alter completed attempt grading.
CREATE TABLE IF NOT EXISTS `test_attempt_question_keys` (
    `attempt_question_id` BIGINT(20) UNSIGNED NOT NULL,
    `answer_key_snapshot` JSON NOT NULL,
    PRIMARY KEY (`attempt_question_id`),
    CONSTRAINT `fk_test_attempt_question_keys_attempt_question`
        FOREIGN KEY (`attempt_question_id`) REFERENCES `test_attempt_questions` (`id`)
        ON DELETE CASCADE ON UPDATE CASCADE
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

-- Seed only the required certification series. They remain unpublished until
-- valid question banks are loaded; no placeholder questions or answer keys are seeded.
INSERT IGNORE INTO `test_series`
    (`code`, `title`, `short_name`, `description`, `passing_percentage`, `is_published`)
VALUES
    ('AZ-900', 'Microsoft Azure Fundamentals', 'AZ-900',
     'Microsoft Azure Fundamentals certification test series.', 70.00, 0),
    ('AI-901', 'Microsoft Azure AI Fundamentals', 'AI-901',
     'Microsoft Azure AI Fundamentals certification test series.', 70.00, 0),
    ('PL-900', 'Microsoft Power Platform Fundamentals', 'PL-900',
     'Microsoft Power Platform Fundamentals certification test series.', 70.00, 0),
    ('DP-900', 'Microsoft Azure Data Fundamentals', 'DP-900',
     'Microsoft Azure Data Fundamentals certification test series.', 70.00, 0),
    ('CISCO-CYBER', 'Cisco Cybersecurity', 'Cisco Cybersecurity',
     'Cisco Cybersecurity certification test series.', 70.00, 0);
