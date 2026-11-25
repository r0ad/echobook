CREATE TABLE eb_outline_version (
  book_id    VARCHAR(36) NOT NULL,
  version    INT         NOT NULL,
  created_at TIMESTAMP   NOT NULL,
  PRIMARY KEY (book_id, version)
);

CREATE TABLE eb_outline_node (
  id         VARCHAR(36)  NOT NULL PRIMARY KEY,
  book_id    VARCHAR(36)  NOT NULL,
  version    INT          NOT NULL,
  node_type  VARCHAR(10)  NOT NULL,
  theme      VARCHAR(20)  NULL,
  parent_id  VARCHAR(36)  NULL,
  story_id   VARCHAR(36)  NULL,
  order_no   INT          NOT NULL,
  title      VARCHAR(120) NULL,
  created_at TIMESTAMP    NOT NULL
);

CREATE INDEX idx_outline_node ON eb_outline_node (book_id, version, parent_id, order_no);
