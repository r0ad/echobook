ALTER TABLE eb_book ADD COLUMN trashed_at TIMESTAMP NULL;
ALTER TABLE eb_book ADD COLUMN trashed_by VARCHAR(36) NULL;

CREATE INDEX idx_eb_book_trashed ON eb_book (owner_id, trashed_at);
