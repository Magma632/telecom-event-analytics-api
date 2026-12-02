CREATE TABLE network_events (
    event_id          VARCHAR(128) PRIMARY KEY,
    tower_id          VARCHAR(64) NOT NULL,
    event_type        VARCHAR(32) NOT NULL,
    occurred_at       TIMESTAMPTZ NOT NULL,
    latency_ms        BIGINT,
    bytes_transferred BIGINT,
    created_at        TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT network_events_type_check
        CHECK (event_type IN ('CONNECTION_SUCCESS', 'CONNECTION_FAILURE', 'LATENCY_SAMPLE', 'DATA_USAGE')),
    CONSTRAINT network_events_latency_check CHECK (latency_ms IS NULL OR latency_ms >= 0),
    CONSTRAINT network_events_bytes_check CHECK (bytes_transferred IS NULL OR bytes_transferred >= 0)
);

CREATE INDEX network_events_tower_time_idx ON network_events (tower_id, occurred_at);
CREATE INDEX network_events_type_time_idx ON network_events (event_type, occurred_at);

