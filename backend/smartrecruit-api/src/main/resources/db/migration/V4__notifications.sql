-- SmartRecruit AI - notifications e-mail aux candidats (changements de statut, entretiens).
-- Journal minimal : aucun contenu de message ni adresse e-mail n'est conservé, seulement le type, la référence
-- métier (ex. application#12), le résultat de l'envoi et la classe d'erreur éventuelle.

CREATE TABLE notification_logs (
    id         BIGSERIAL PRIMARY KEY,
    user_id    BIGINT       REFERENCES users(id) ON DELETE SET NULL,
    type       VARCHAR(40)  NOT NULL,
    related    VARCHAR(40),
    status     VARCHAR(10)  NOT NULL CHECK (status IN ('SENT','FAILED','SKIPPED')),
    detail     VARCHAR(200),
    created_at TIMESTAMPTZ  NOT NULL DEFAULT now()
);
CREATE INDEX ix_notification_logs_created ON notification_logs (created_at DESC);
