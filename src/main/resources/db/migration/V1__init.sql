CREATE TABLE IF NOT EXISTS logs
(
    id           BIGINT GENERATED ALWAYS AS IDENTITY,
    server_id    VARCHAR(100) NOT NULL,
    ts           TIMESTAMPTZ  NOT NULL,
    level        VARCHAR(10)  NOT NULL,
    message      TEXT         NOT NULL,
    message_hash CHAR(64)     NOT NULL,
    ingested_at  TIMESTAMPTZ  NOT NULL DEFAULT now(),
    PRIMARY KEY (id, ts),
    UNIQUE (server_id, ts, level, message_hash)
) PARTITION BY RANGE (ts);

CREATE INDEX IF NOT EXISTS idx_logs_server_time ON logs (server_id, ts DESC);
CREATE INDEX IF NOT EXISTS idx_logs_level_time ON logs (level, ts DESC);