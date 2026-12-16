CREATE TABLE eb_guest_capture_invite (
    id VARCHAR(36) PRIMARY KEY,
    book_id VARCHAR(36) NOT NULL,
    token_hash VARCHAR(64) NOT NULL,
    created_by VARCHAR(36) NOT NULL,
    created_at TIMESTAMP NOT NULL,
    expires_at TIMESTAMP NOT NULL,
    CONSTRAINT uk_eb_guest_capture_token_hash UNIQUE (token_hash)
);

CREATE INDEX idx_eb_guest_capture_book ON eb_guest_capture_invite (book_id);
