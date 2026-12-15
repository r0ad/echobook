CREATE TABLE eb_story_confirmation (
  id VARCHAR(36) PRIMARY KEY,
  book_id VARCHAR(36) NOT NULL,
  story_id VARCHAR(36) NOT NULL,
  revision INT NOT NULL,
  source VARCHAR(16) NOT NULL,
  draft_id VARCHAR(36),
  confirmed_by VARCHAR(36) NOT NULL,
  confirmed_at TIMESTAMP NOT NULL,
  CONSTRAINT ck_story_confirmation_revision CHECK (revision >= 1),
  CONSTRAINT uq_story_confirmation_story_revision UNIQUE (story_id, revision),
  CONSTRAINT ck_story_confirmation_source CHECK (source IN ('ORIGINAL', 'DRAFT')),
  CONSTRAINT ck_story_confirmation_source_draft CHECK (
    (source = 'DRAFT' AND draft_id IS NOT NULL)
    OR (source = 'ORIGINAL' AND draft_id IS NULL)
  )
);

CREATE INDEX idx_story_confirmation_book
  ON eb_story_confirmation (book_id, story_id, revision);
