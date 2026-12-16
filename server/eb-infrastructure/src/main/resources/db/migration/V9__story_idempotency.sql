ALTER TABLE eb_story ADD COLUMN idempotency_key VARCHAR(100);
CREATE UNIQUE INDEX ux_eb_story_idempotency
    ON eb_story (book_id, author_id, idempotency_key);
