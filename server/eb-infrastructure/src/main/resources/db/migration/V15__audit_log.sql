CREATE TABLE eb_audit_log (
  id         BIGINT UNSIGNED NOT NULL AUTO_INCREMENT PRIMARY KEY,
  actor_id   VARCHAR(64)     NULL,
  action     VARCHAR(60)     NOT NULL,
  target     VARCHAR(120)    NULL,
  ip         VARCHAR(45)     NULL,
  ua         VARCHAR(255)    NULL,
  detail     JSON            NULL,
  created_at DATETIME(3)     NOT NULL,
  KEY idx_audit_actor (actor_id, created_at),
  KEY idx_audit_target (target, created_at),
  KEY idx_audit_created (created_at)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='安全审计';
