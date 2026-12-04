CREATE TABLE incidents (
    id UUID PRIMARY KEY,
    title VARCHAR(200) NOT NULL CHECK (length(btrim(title)) > 0),
    location VARCHAR(255) NOT NULL CHECK (length(btrim(location)) > 0),
    created_at TIMESTAMPTZ NOT NULL
);

CREATE INDEX idx_incidents_created ON incidents (created_at DESC, id DESC);

ALTER TABLE relief_requests ADD COLUMN incident_id UUID;
ALTER TABLE relief_requests ADD CONSTRAINT fk_relief_requests_incident
    FOREIGN KEY (incident_id) REFERENCES incidents (id) ON DELETE RESTRICT;

CREATE INDEX idx_relief_requests_incident_created
    ON relief_requests (incident_id, created_at DESC, id DESC);
