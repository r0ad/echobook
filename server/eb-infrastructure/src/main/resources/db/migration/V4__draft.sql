CREATE TABLE eb_draft (
  id VARCHAR(36) PRIMARY KEY,
  book_id VARCHAR(36) NOT NULL,
  story_id VARCHAR(36) NOT NULL,
  version INT NOT NULL,
  title VARCHAR(80) NOT NULL,
  status VARCHAR(16) NOT NULL,
  generated_by VARCHAR(32) NOT NULL,
  created_at TIMESTAMP NOT NULL,
  CONSTRAINT uk_eb_draft_story_version UNIQUE (story_id, version)
);

CREATE INDEX idx_eb_draft_book ON eb_draft (book_id);
CREATE INDEX idx_eb_draft_story ON eb_draft (story_id);

CREATE TABLE eb_draft_paragraph (
  id VARCHAR(36) PRIMARY KEY,
  draft_id VARCHAR(36) NOT NULL,
  order_no INT NOT NULL,
  paragraph_text VARCHAR(2000) NOT NULL,
  source_quote VARCHAR(1000) NOT NULL,
  needs_confirmation BOOLEAN NOT NULL,
  created_at TIMESTAMP NOT NULL
);

CREATE INDEX idx_eb_draft_paragraph_draft ON eb_draft_paragraph (draft_id, order_no);
