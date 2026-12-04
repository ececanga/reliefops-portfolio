CREATE TABLE relief_requests (
    id UUID PRIMARY KEY,
    description VARCHAR(2000) NOT NULL CHECK (length(btrim(description)) > 0),
    location VARCHAR(255) NOT NULL CHECK (length(btrim(location)) > 0),
    urgency VARCHAR(10) NOT NULL CHECK (urgency IN ('LOW', 'MEDIUM', 'HIGH', 'CRITICAL')),
    status VARCHAR(20) NOT NULL CHECK (status IN ('OPEN', 'IN_PROGRESS', 'FULFILLED', 'CANCELLED')),
    created_at TIMESTAMPTZ NOT NULL,
    updated_at TIMESTAMPTZ NOT NULL,
    version BIGINT NOT NULL DEFAULT 0
);

CREATE INDEX idx_relief_requests_created ON relief_requests (created_at DESC, id DESC);
CREATE INDEX idx_relief_requests_status_created ON relief_requests (status, created_at DESC, id DESC);
