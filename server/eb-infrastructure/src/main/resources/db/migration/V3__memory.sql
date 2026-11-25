CREATE TABLE eb_memory (
  id VARCHAR(36) PRIMARY KEY,
  book_id VARCHAR(36) NOT NULL,
  story_id VARCHAR(36) NOT NULL,
  type VARCHAR(16) NOT NULL,
  memory_value VARCHAR(200) NOT NULL,
  normalized_value VARCHAR(200) NOT NULL,
  quote VARCHAR(1000) NOT NULL,
  status VARCHAR(16) NOT NULL,
  created_at TIMESTAMP NOT NULL,
  updated_at TIMESTAMP NOT NULL,
  CONSTRAINT uk_eb_memory_source UNIQUE (story_id, type, normalized_value)
);

CREATE INDEX idx_eb_memory_book_status ON eb_memory (book_id, status);
CREATE INDEX idx_eb_memory_story ON eb_memory (story_id);
