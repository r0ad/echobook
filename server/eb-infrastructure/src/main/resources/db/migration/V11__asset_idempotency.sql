ALTER TABLE eb_asset ADD COLUMN idempotency_key VARCHAR(100);
CREATE UNIQUE INDEX ux_eb_asset_idempotency
    ON eb_asset (book_id, uploader_id, idempotency_key);
