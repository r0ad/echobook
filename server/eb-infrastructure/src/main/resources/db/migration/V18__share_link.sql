CREATE TABLE eb_share_link (
  id VARCHAR(36) PRIMARY KEY,
  book_id VARCHAR(36) NOT NULL,
  draft_id VARCHAR(36) NOT NULL,
  token_hash VARCHAR(64) NOT NULL UNIQUE,
  created_at TIMESTAMP NOT NULL,
  expires_at TIMESTAMP NOT NULL
);
CREATE INDEX idx_share_link_book ON eb_share_link (book_id);
CREATE INDEX idx_share_link_draft ON eb_share_link (draft_id);
