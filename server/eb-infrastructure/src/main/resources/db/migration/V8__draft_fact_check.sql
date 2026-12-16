ALTER TABLE eb_draft_paragraph ADD COLUMN verification_status VARCHAR(16) NOT NULL DEFAULT 'UNVERIFIED';

CREATE TABLE eb_draft_fact (
  id VARCHAR(36) PRIMARY KEY,
  draft_id VARCHAR(36) NOT NULL,
  paragraph_id VARCHAR(36) NOT NULL,
  fact_order INT NOT NULL,
  fact_type VARCHAR(24) NOT NULL,
  fact_value VARCHAR(256) NOT NULL,
  status VARCHAR(16) NOT NULL,
  evidence VARCHAR(512) NOT NULL,
  resolution VARCHAR(16) NOT NULL DEFAULT 'PENDING',
  resolved_by VARCHAR(64),
  resolved_at TIMESTAMP,
  CONSTRAINT fk_eb_draft_fact_paragraph FOREIGN KEY (paragraph_id)
    REFERENCES eb_draft_paragraph (id) ON DELETE CASCADE
);

CREATE INDEX idx_eb_draft_fact_paragraph ON eb_draft_fact (paragraph_id, fact_order);
CREATE INDEX idx_eb_draft_fact_draft ON eb_draft_fact (draft_id, resolution);
