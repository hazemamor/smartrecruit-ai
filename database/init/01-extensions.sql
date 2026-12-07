-- Exécuté une seule fois à la création du volume PostgreSQL.
-- pgvector servira aux embeddings (matching sémantique et RAG) dans les phases IA.
CREATE EXTENSION IF NOT EXISTS vector;
CREATE EXTENSION IF NOT EXISTS pg_trgm;
