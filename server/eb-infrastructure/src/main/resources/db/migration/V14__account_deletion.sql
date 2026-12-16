ALTER TABLE eb_user ADD COLUMN status TINYINT NOT NULL DEFAULT 1;
ALTER TABLE eb_user ADD COLUMN deletion_requested_at TIMESTAMP NULL;
ALTER TABLE eb_user ADD COLUMN deletion_due_at TIMESTAMP NULL;

CREATE INDEX idx_eb_user_deletion_due ON eb_user (status, deletion_due_at);
