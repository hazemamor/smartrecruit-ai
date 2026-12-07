-- SmartRecruit AI - schéma initial (Phases 2 à 5)

CREATE TABLE users (
    id            BIGSERIAL PRIMARY KEY,
    full_name     VARCHAR(150) NOT NULL,
    email         VARCHAR(180) NOT NULL,
    password_hash VARCHAR(100) NOT NULL,
    role          VARCHAR(20)  NOT NULL CHECK (role IN ('ADMIN','RECRUITER','CANDIDATE')),
    enabled       BOOLEAN      NOT NULL DEFAULT TRUE,
    created_at    TIMESTAMPTZ  NOT NULL DEFAULT now()
);
CREATE UNIQUE INDEX ux_users_email ON users (lower(email));

CREATE TABLE jobs (
    id               BIGSERIAL PRIMARY KEY,
    title            VARCHAR(200) NOT NULL,
    description      TEXT         NOT NULL,
    department       VARCHAR(120),
    location         VARCHAR(120),
    contract_type    VARCHAR(40),
    experience_level VARCHAR(40),
    education_level  VARCHAR(60),
    publication_date TIMESTAMPTZ,
    deadline         DATE,
    status           VARCHAR(20)  NOT NULL CHECK (status IN ('DRAFT','PUBLISHED','CLOSED')),
    created_by       BIGINT       NOT NULL REFERENCES users(id),
    created_at       TIMESTAMPTZ  NOT NULL DEFAULT now()
);
CREATE INDEX ix_jobs_status ON jobs (status);
CREATE INDEX ix_jobs_created_by ON jobs (created_by);

CREATE TABLE job_required_skills (
    job_id BIGINT      NOT NULL REFERENCES jobs(id) ON DELETE CASCADE,
    skill  VARCHAR(80) NOT NULL
);
CREATE INDEX ix_job_required_skills_job ON job_required_skills (job_id);

CREATE TABLE job_nice_skills (
    job_id BIGINT      NOT NULL REFERENCES jobs(id) ON DELETE CASCADE,
    skill  VARCHAR(80) NOT NULL
);
CREATE INDEX ix_job_nice_skills_job ON job_nice_skills (job_id);

CREATE TABLE resumes (
    id            BIGSERIAL PRIMARY KEY,
    owner_id      BIGINT       NOT NULL REFERENCES users(id),
    original_name VARCHAR(255) NOT NULL,
    stored_name   VARCHAR(100) NOT NULL UNIQUE,
    content_type  VARCHAR(100) NOT NULL,
    size_bytes    BIGINT       NOT NULL,
    version       INTEGER      NOT NULL,
    uploaded_at   TIMESTAMPTZ  NOT NULL DEFAULT now()
);
CREATE INDEX ix_resumes_owner ON resumes (owner_id);

CREATE TABLE applications (
    id           BIGSERIAL PRIMARY KEY,
    candidate_id BIGINT      NOT NULL REFERENCES users(id),
    job_id       BIGINT      NOT NULL REFERENCES jobs(id),
    resume_id    BIGINT      REFERENCES resumes(id),
    cover_letter TEXT,
    status       VARCHAR(20) NOT NULL CHECK (status IN
                 ('SUBMITTED','UNDER_REVIEW','SHORTLISTED','INTERVIEW','ACCEPTED','REJECTED','WITHDRAWN')),
    created_at   TIMESTAMPTZ NOT NULL DEFAULT now(),
    updated_at   TIMESTAMPTZ NOT NULL DEFAULT now(),
    CONSTRAINT ux_application_candidate_job UNIQUE (candidate_id, job_id)
);
CREATE INDEX ix_applications_job ON applications (job_id);
CREATE INDEX ix_applications_status ON applications (status);

CREATE TABLE interviews (
    id             BIGSERIAL PRIMARY KEY,
    application_id BIGINT       NOT NULL REFERENCES applications(id) ON DELETE CASCADE,
    scheduled_at   TIMESTAMPTZ  NOT NULL,
    format         VARCHAR(30)  NOT NULL,
    location       VARCHAR(255),
    status         VARCHAR(20)  NOT NULL CHECK (status IN ('SCHEDULED','COMPLETED','CANCELLED')),
    score          INTEGER CHECK (score BETWEEN 0 AND 10),
    notes          TEXT,
    evaluation     TEXT,
    created_at     TIMESTAMPTZ  NOT NULL DEFAULT now()
);
CREATE INDEX ix_interviews_application ON interviews (application_id);
CREATE INDEX ix_interviews_scheduled ON interviews (scheduled_at);

CREATE TABLE audit_logs (
    id         BIGSERIAL PRIMARY KEY,
    actor      VARCHAR(180) NOT NULL,
    action     VARCHAR(80)  NOT NULL,
    target     VARCHAR(200),
    created_at TIMESTAMPTZ  NOT NULL DEFAULT now()
);
CREATE INDEX ix_audit_created ON audit_logs (created_at DESC);
