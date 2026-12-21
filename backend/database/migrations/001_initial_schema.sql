-- Shaftoli database schema (MySQL 8.0+ or MariaDB 10.6+).
-- Times are stored in UTC: the backend sets the session time zone to +00:00.

CREATE TABLE users (
    id                BIGINT UNSIGNED NOT NULL AUTO_INCREMENT PRIMARY KEY,
    email             VARCHAR(190) NOT NULL,
    password_hash     VARCHAR(255) NOT NULL,
    role              ENUM('job_hunter', 'recruiter') NOT NULL,
    email_verified_at DATETIME NULL,
    created_at        DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at        DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    UNIQUE KEY uq_users_email (email)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

-- Profile of a job seeker. "email" here is the contact address shown to recruiters,
-- which may differ from the sign-in address in users.email.
CREATE TABLE job_hunter_profiles (
    user_id            BIGINT UNSIGNED NOT NULL PRIMARY KEY,
    name               VARCHAR(80) NOT NULL,
    gender             VARCHAR(10) NOT NULL DEFAULT '',
    address            TEXT NULL,
    education          TEXT NULL,
    email              VARCHAR(190) NOT NULL DEFAULT '',
    phone              VARCHAR(30) NOT NULL DEFAULT '',
    skills             TEXT NULL,
    field              VARCHAR(120) NOT NULL DEFAULT '',
    self_intro         TEXT NULL,
    work_history       TEXT NULL,
    resume_path        VARCHAR(255) NULL,
    resume_name        VARCHAR(190) NULL,
    resume_size        INT UNSIGNED NULL,
    resume_uploaded_at DATETIME NULL,
    CONSTRAINT fk_hunter_user FOREIGN KEY (user_id) REFERENCES users (id) ON DELETE CASCADE
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE TABLE recruiter_profiles (
    user_id    BIGINT UNSIGNED NOT NULL PRIMARY KEY,
    name       VARCHAR(80) NOT NULL,
    address    TEXT NULL,
    email      VARCHAR(190) NOT NULL DEFAULT '',
    phone      VARCHAR(30) NOT NULL DEFAULT '',
    field      VARCHAR(120) NOT NULL DEFAULT '',
    self_intro TEXT NULL,
    website    VARCHAR(255) NOT NULL DEFAULT '',
    employees  VARCHAR(9) NOT NULL DEFAULT '',
    CONSTRAINT fk_recruiter_user FOREIGN KEY (user_id) REFERENCES users (id) ON DELETE CASCADE
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

-- Sign-in sessions. Only a SHA-256 hash of each bearer token is stored.
CREATE TABLE auth_tokens (
    id         BIGINT UNSIGNED NOT NULL AUTO_INCREMENT PRIMARY KEY,
    user_id    BIGINT UNSIGNED NOT NULL,
    token_hash CHAR(64) CHARACTER SET ascii NOT NULL,
    created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
    expires_at DATETIME NOT NULL,
    UNIQUE KEY uq_auth_tokens_hash (token_hash),
    KEY ix_auth_tokens_user (user_id),
    CONSTRAINT fk_auth_tokens_user FOREIGN KEY (user_id) REFERENCES users (id) ON DELETE CASCADE
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

-- One-time links sent by email to confirm an address or reset a password.
CREATE TABLE email_tokens (
    id         BIGINT UNSIGNED NOT NULL AUTO_INCREMENT PRIMARY KEY,
    user_id    BIGINT UNSIGNED NOT NULL,
    purpose    ENUM('verify_email', 'reset_password') NOT NULL,
    token_hash CHAR(64) CHARACTER SET ascii NOT NULL,
    created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
    expires_at DATETIME NOT NULL,
    used_at    DATETIME NULL,
    UNIQUE KEY uq_email_tokens_hash (token_hash),
    KEY ix_email_tokens_user (user_id, purpose),
    CONSTRAINT fk_email_tokens_user FOREIGN KEY (user_id) REFERENCES users (id) ON DELETE CASCADE
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

-- Failed sign-ins and email requests, used to slow down guessing.
CREATE TABLE rate_limits (
    id         BIGINT UNSIGNED NOT NULL AUTO_INCREMENT PRIMARY KEY,
    bucket     VARCHAR(255) NOT NULL,
    created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
    KEY ix_rate_limits_bucket (bucket, created_at)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE TABLE jobs (
    id           BIGINT UNSIGNED NOT NULL AUTO_INCREMENT PRIMARY KEY,
    recruiter_id BIGINT UNSIGNED NOT NULL,
    title        VARCHAR(80) NOT NULL,
    company      VARCHAR(80) NOT NULL,
    address      TEXT NULL,
    state        VARCHAR(80) NOT NULL DEFAULT '',
    country      VARCHAR(80) NOT NULL DEFAULT '',
    salary       DECIMAL(12, 2) NULL,
    education    VARCHAR(120) NOT NULL DEFAULT '',
    time_from    CHAR(5) NOT NULL DEFAULT '',
    time_until   CHAR(5) NOT NULL DEFAULT '',
    phone        VARCHAR(30) NOT NULL DEFAULT '',
    email        VARCHAR(190) NOT NULL DEFAULT '',
    description  TEXT NULL,
    skills       TEXT NULL,
    field        VARCHAR(120) NOT NULL DEFAULT '',
    category     TEXT NULL,
    deadline     DATE NULL,
    created_at   DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at   DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    KEY ix_jobs_recruiter (recruiter_id),
    KEY ix_jobs_field (field),
    KEY ix_jobs_created (created_at),
    CONSTRAINT fk_jobs_recruiter FOREIGN KEY (recruiter_id) REFERENCES users (id) ON DELETE CASCADE
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE TABLE favorites (
    user_id    BIGINT UNSIGNED NOT NULL,
    job_id     BIGINT UNSIGNED NOT NULL,
    created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
    PRIMARY KEY (user_id, job_id),
    KEY ix_favorites_job (job_id),
    CONSTRAINT fk_favorites_user FOREIGN KEY (user_id) REFERENCES users (id) ON DELETE CASCADE,
    CONSTRAINT fk_favorites_job FOREIGN KEY (job_id) REFERENCES jobs (id) ON DELETE CASCADE
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

-- An application keeps a copy of what the applicant sent, so later profile edits don't change it.
CREATE TABLE applications (
    id             BIGINT UNSIGNED NOT NULL AUTO_INCREMENT PRIMARY KEY,
    job_id         BIGINT UNSIGNED NOT NULL,
    applicant_id   BIGINT UNSIGNED NOT NULL,
    recruiter_id   BIGINT UNSIGNED NOT NULL,
    applicant_name VARCHAR(80) NOT NULL,
    gender         VARCHAR(10) NOT NULL DEFAULT '',
    education      TEXT NULL,
    skills         TEXT NULL,
    email          VARCHAR(190) NOT NULL DEFAULT '',
    phone          VARCHAR(30) NOT NULL DEFAULT '',
    experience     VARCHAR(80) NOT NULL DEFAULT '',
    status         ENUM('applied', 'reviewed', 'interview', 'offer', 'rejected') NOT NULL DEFAULT 'applied',
    created_at     DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at     DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    UNIQUE KEY uq_applications_job_applicant (job_id, applicant_id),
    KEY ix_applications_applicant (applicant_id),
    KEY ix_applications_recruiter (recruiter_id),
    CONSTRAINT fk_applications_job FOREIGN KEY (job_id) REFERENCES jobs (id) ON DELETE CASCADE,
    CONSTRAINT fk_applications_applicant FOREIGN KEY (applicant_id) REFERENCES users (id) ON DELETE CASCADE,
    CONSTRAINT fk_applications_recruiter FOREIGN KEY (recruiter_id) REFERENCES users (id) ON DELETE CASCADE
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

-- Every step an application went through, for the status timeline.
CREATE TABLE application_status_history (
    id             BIGINT UNSIGNED NOT NULL AUTO_INCREMENT PRIMARY KEY,
    application_id BIGINT UNSIGNED NOT NULL,
    status         ENUM('applied', 'reviewed', 'interview', 'offer', 'rejected') NOT NULL,
    changed_by     BIGINT UNSIGNED NULL,
    created_at     DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
    KEY ix_status_history_application (application_id, id),
    CONSTRAINT fk_status_history_application FOREIGN KEY (application_id) REFERENCES applications (id) ON DELETE CASCADE,
    CONSTRAINT fk_status_history_user FOREIGN KEY (changed_by) REFERENCES users (id) ON DELETE SET NULL
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

-- Chat between an applicant and the recruiter, one conversation per application.
CREATE TABLE messages (
    id             BIGINT UNSIGNED NOT NULL AUTO_INCREMENT PRIMARY KEY,
    application_id BIGINT UNSIGNED NOT NULL,
    sender_id      BIGINT UNSIGNED NOT NULL,
    body           TEXT NOT NULL,
    created_at     DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
    KEY ix_messages_application (application_id, id),
    CONSTRAINT fk_messages_application FOREIGN KEY (application_id) REFERENCES applications (id) ON DELETE CASCADE,
    CONSTRAINT fk_messages_sender FOREIGN KEY (sender_id) REFERENCES users (id) ON DELETE CASCADE
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

-- The last message each side has read, for unread counts.
CREATE TABLE message_reads (
    application_id       BIGINT UNSIGNED NOT NULL,
    user_id              BIGINT UNSIGNED NOT NULL,
    last_read_message_id BIGINT UNSIGNED NOT NULL DEFAULT 0,
    PRIMARY KEY (application_id, user_id),
    CONSTRAINT fk_message_reads_application FOREIGN KEY (application_id) REFERENCES applications (id) ON DELETE CASCADE,
    CONSTRAINT fk_message_reads_user FOREIGN KEY (user_id) REFERENCES users (id) ON DELETE CASCADE
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

-- Firebase Cloud Messaging registration tokens, one row per installed app.
CREATE TABLE devices (
    id         BIGINT UNSIGNED NOT NULL AUTO_INCREMENT PRIMARY KEY,
    user_id    BIGINT UNSIGNED NOT NULL,
    token      VARCHAR(512) CHARACTER SET ascii NOT NULL,
    platform   VARCHAR(16) NOT NULL DEFAULT 'android',
    created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    UNIQUE KEY uq_devices_token (token),
    KEY ix_devices_user (user_id),
    CONSTRAINT fk_devices_user FOREIGN KEY (user_id) REFERENCES users (id) ON DELETE CASCADE
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

-- Push notifications waiting to be sent. Sent right after each request, and retried by cli/send-push.php.
CREATE TABLE push_outbox (
    id              BIGINT UNSIGNED NOT NULL AUTO_INCREMENT PRIMARY KEY,
    device_id       BIGINT UNSIGNED NOT NULL,
    payload         JSON NOT NULL,
    attempts        TINYINT UNSIGNED NOT NULL DEFAULT 0,
    next_attempt_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
    sent_at         DATETIME NULL,
    failed_at       DATETIME NULL,
    last_error      VARCHAR(500) NULL,
    created_at      DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
    KEY ix_push_outbox_pending (sent_at, failed_at, next_attempt_at),
    CONSTRAINT fk_push_outbox_device FOREIGN KEY (device_id) REFERENCES devices (id) ON DELETE CASCADE
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

-- A job seeker's saved search. With notify on, they get a job alert for each new match.
CREATE TABLE saved_searches (
    id               BIGINT UNSIGNED NOT NULL AUTO_INCREMENT PRIMARY KEY,
    user_id          BIGINT UNSIGNED NOT NULL,
    name             VARCHAR(80) NOT NULL,
    query            VARCHAR(200) NOT NULL DEFAULT '',
    field            VARCHAR(120) NOT NULL DEFAULT '',
    education        VARCHAR(120) NOT NULL DEFAULT '',
    country          VARCHAR(80) NOT NULL DEFAULT '',
    state            VARCHAR(80) NOT NULL DEFAULT '',
    salary_min       DECIMAL(12, 2) NULL,
    salary_max       DECIMAL(12, 2) NULL,
    notify           TINYINT(1) NOT NULL DEFAULT 1,
    created_at       DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
    last_notified_at DATETIME NULL,
    KEY ix_saved_searches_user (user_id),
    KEY ix_saved_searches_notify (notify),
    CONSTRAINT fk_saved_searches_user FOREIGN KEY (user_id) REFERENCES users (id) ON DELETE CASCADE
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

-- Which jobs each saved search already alerted about, so nobody is told twice.
CREATE TABLE job_alert_deliveries (
    saved_search_id BIGINT UNSIGNED NOT NULL,
    job_id          BIGINT UNSIGNED NOT NULL,
    created_at      DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
    PRIMARY KEY (saved_search_id, job_id),
    CONSTRAINT fk_alert_deliveries_search FOREIGN KEY (saved_search_id) REFERENCES saved_searches (id) ON DELETE CASCADE,
    CONSTRAINT fk_alert_deliveries_job FOREIGN KEY (job_id) REFERENCES jobs (id) ON DELETE CASCADE
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;
