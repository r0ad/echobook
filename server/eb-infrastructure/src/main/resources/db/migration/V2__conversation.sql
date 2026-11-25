CREATE TABLE eb_conversation (
    id VARCHAR(36) PRIMARY KEY,
    book_id VARCHAR(36) NOT NULL,
    storyteller_id VARCHAR(36),
    state VARCHAR(20) NOT NULL,
    last_turn_id VARCHAR(36),
    created_at TIMESTAMP NOT NULL,
    updated_at TIMESTAMP NOT NULL
);

CREATE INDEX idx_eb_conversation_book ON eb_conversation (book_id, updated_at);

CREATE TABLE eb_message (
    id VARCHAR(36) PRIMARY KEY,
    conversation_id VARCHAR(36) NOT NULL,
    turn_id VARCHAR(36) NOT NULL,
    role VARCHAR(20) NOT NULL,
    content TEXT NOT NULL,
    created_at TIMESTAMP NOT NULL
);

CREATE INDEX idx_eb_message_conversation ON eb_message (conversation_id, created_at);
CREATE INDEX idx_eb_message_turn ON eb_message (turn_id);
