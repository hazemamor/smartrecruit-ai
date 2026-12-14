-- SmartRecruit AI - Phase 8 : résultats de matching calculés par le service ML (FastAPI)
-- Un résultat est conservé à chaque calcul : la date, la version du modèle, ses paramètres et les critères utilisés
-- restent traçables (règle de gestion « Les résultats IA conservent la date, la version du modèle et les critères »).

CREATE TABLE matching_results (
    id                        BIGSERIAL PRIMARY KEY,
    application_id            BIGINT           NOT NULL REFERENCES applications(id) ON DELETE CASCADE,
    score                     INTEGER CHECK (score BETWEEN 0 AND 100),   -- NULL : CV sans texte exploitable
    engine                    VARCHAR(40)      NOT NULL,
    model_version             VARCHAR(80)      NOT NULL,
    parameters                TEXT,
    text_similarity           DOUBLE PRECISION,
    experience_years          DOUBLE PRECISION,
    required_experience_years DOUBLE PRECISION,
    education_detected        VARCHAR(60),
    required_education        VARCHAR(40),
    analysis_limits           TEXT,
    computed_by               BIGINT           REFERENCES users(id) ON DELETE SET NULL,
    computed_at               TIMESTAMPTZ      NOT NULL DEFAULT now()
);
CREATE INDEX ix_matching_results_application ON matching_results (application_id, id DESC);

CREATE TABLE matching_details (
    id               BIGSERIAL PRIMARY KEY,
    result_id        BIGINT           NOT NULL REFERENCES matching_results(id) ON DELETE CASCADE,
    criterion        VARCHAR(20)      NOT NULL,
    label            VARCHAR(60)      NOT NULL,
    weight           DOUBLE PRECISION NOT NULL,
    effective_weight DOUBLE PRECISION,
    crit_value       DOUBLE PRECISION,
    contribution     DOUBLE PRECISION,
    available        BOOLEAN          NOT NULL,
    explanation      VARCHAR(500)     NOT NULL
);
CREATE INDEX ix_matching_details_result ON matching_details (result_id);

CREATE TABLE matching_skills (
    id        BIGSERIAL PRIMARY KEY,
    result_id BIGINT      NOT NULL REFERENCES matching_results(id) ON DELETE CASCADE,
    skill     VARCHAR(80) NOT NULL,
    kind      VARCHAR(10) NOT NULL CHECK (kind IN ('REQUIRED','NICE')),
    matched   BOOLEAN     NOT NULL
);
CREATE INDEX ix_matching_skills_result ON matching_skills (result_id);
