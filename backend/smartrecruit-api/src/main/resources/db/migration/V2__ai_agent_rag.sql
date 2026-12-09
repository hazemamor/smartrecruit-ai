-- SmartRecruit AI - Phase 7 : agent IA, RAG (pgvector), garde-fous et audit IA

CREATE EXTENSION IF NOT EXISTS vector;

-- Passages indexés (géré par Spring AI PgVectorStore). La colonne embedding n'a volontairement pas de
-- dimension fixe : le fournisseur d'embeddings reste configurable (1536, 768, ...). Recherche exacte,
-- adaptée à un corpus RH de quelques milliers de passages.
CREATE TABLE vector_store (
    id        UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    content   TEXT,
    metadata  JSON,
    embedding vector
);

-- Documents RH indexés pour le RAG (les passages sont dans vector_store, reliés par metadata.documentId)
CREATE TABLE documents (
    id            BIGSERIAL PRIMARY KEY,
    title         VARCHAR(200) NOT NULL,
    category      VARCHAR(40)  NOT NULL,
    visibility    VARCHAR(10)  NOT NULL CHECK (visibility IN ('STAFF','ADMIN')),
    original_name VARCHAR(255) NOT NULL,
    size_bytes    BIGINT       NOT NULL,
    chunk_count   INTEGER      NOT NULL,
    uploaded_by   BIGINT       NOT NULL REFERENCES users(id),
    created_at    TIMESTAMPTZ  NOT NULL DEFAULT now()
);
CREATE INDEX ix_documents_visibility ON documents (visibility);

CREATE TABLE chat_sessions (
    id         BIGSERIAL PRIMARY KEY,
    user_id    BIGINT       NOT NULL REFERENCES users(id) ON DELETE CASCADE,
    title      VARCHAR(120) NOT NULL,
    created_at TIMESTAMPTZ  NOT NULL DEFAULT now(),
    updated_at TIMESTAMPTZ  NOT NULL DEFAULT now()
);
CREATE INDEX ix_chat_sessions_user ON chat_sessions (user_id, updated_at DESC);

CREATE TABLE chat_messages (
    id         BIGSERIAL PRIMARY KEY,
    session_id BIGINT      NOT NULL REFERENCES chat_sessions(id) ON DELETE CASCADE,
    role       VARCHAR(12) NOT NULL CHECK (role IN ('USER','ASSISTANT')),
    content    TEXT        NOT NULL,
    sources    TEXT,
    created_at TIMESTAMPTZ NOT NULL DEFAULT now()
);
CREATE INDEX ix_chat_messages_session ON chat_messages (session_id, id);

-- Journal des opérations IA : on n'y stocke ni le texte des messages ni de données personnelles
CREATE TABLE ai_audit_logs (
    id         BIGSERIAL PRIMARY KEY,
    actor      VARCHAR(180) NOT NULL,
    kind       VARCHAR(30)  NOT NULL,
    detail     VARCHAR(300),
    blocked    BOOLEAN      NOT NULL DEFAULT FALSE,
    created_at TIMESTAMPTZ  NOT NULL DEFAULT now()
);
CREATE INDEX ix_ai_audit_created ON ai_audit_logs (created_at DESC);

-- Actions proposées par l'agent, jamais exécutées sans confirmation humaine explicite
CREATE TABLE ai_pending_actions (
    id             BIGSERIAL PRIMARY KEY,
    user_id        BIGINT      NOT NULL REFERENCES users(id) ON DELETE CASCADE,
    session_id     BIGINT      REFERENCES chat_sessions(id) ON DELETE SET NULL,
    application_id BIGINT      NOT NULL REFERENCES applications(id) ON DELETE CASCADE,
    target_status  VARCHAR(20) NOT NULL,
    reason         VARCHAR(500),
    status         VARCHAR(12) NOT NULL CHECK (status IN ('PENDING','CONFIRMED','CANCELLED')),
    created_at     TIMESTAMPTZ NOT NULL DEFAULT now(),
    expires_at     TIMESTAMPTZ NOT NULL,
    resolved_at    TIMESTAMPTZ
);
CREATE INDEX ix_pending_user ON ai_pending_actions (user_id, status);
