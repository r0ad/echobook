CREATE TABLE eb_user (
    id VARCHAR(36) PRIMARY KEY,
    email VARCHAR(160) NOT NULL,
    display_name VARCHAR(80) NOT NULL,
    created_at TIMESTAMP NOT NULL,
    CONSTRAINT uk_eb_user_email UNIQUE (email)
);

CREATE TABLE eb_book (
    id VARCHAR(36) PRIMARY KEY,
    title VARCHAR(80) NOT NULL,
    subtitle VARCHAR(120),
    dedication VARCHAR(300),
    owner_id VARCHAR(36) NOT NULL,
    status VARCHAR(20) NOT NULL,
    created_at TIMESTAMP NOT NULL,
    updated_at TIMESTAMP NOT NULL
);

CREATE INDEX idx_eb_book_owner ON eb_book (owner_id);
CREATE INDEX idx_eb_book_updated ON eb_book (updated_at);

CREATE TABLE eb_book_member (
    book_id VARCHAR(36) NOT NULL,
    user_id VARCHAR(36) NOT NULL,
    role VARCHAR(20) NOT NULL,
    created_at TIMESTAMP NOT NULL,
    PRIMARY KEY (book_id, user_id)
);

CREATE INDEX idx_eb_member_user ON eb_book_member (user_id);

CREATE TABLE eb_story (
    id VARCHAR(36) PRIMARY KEY,
    book_id VARCHAR(36) NOT NULL,
    author_id VARCHAR(36) NOT NULL,
    content TEXT NOT NULL,
    status VARCHAR(20) NOT NULL,
    word_count INT NOT NULL,
    created_at TIMESTAMP NOT NULL,
    updated_at TIMESTAMP NOT NULL
);

CREATE INDEX idx_eb_story_book ON eb_story (book_id, created_at);

CREATE TABLE eb_asset (
    id VARCHAR(36) PRIMARY KEY,
    book_id VARCHAR(36) NOT NULL,
    uploader_id VARCHAR(36) NOT NULL,
    filename VARCHAR(255) NOT NULL,
    mime VARCHAR(80) NOT NULL,
    size_bytes BIGINT NOT NULL,
    sha256 VARCHAR(64) NOT NULL,
    width INT,
    height INT,
    storage_key VARCHAR(255) NOT NULL,
    created_at TIMESTAMP NOT NULL
);

CREATE INDEX idx_eb_asset_book ON eb_asset (book_id, created_at);
