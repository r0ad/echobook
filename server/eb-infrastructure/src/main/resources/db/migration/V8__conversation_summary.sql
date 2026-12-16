-- 会话摘要：暂停或结束时从用户原话整理的续接线索，供同一本书的新会话参考。
ALTER TABLE eb_conversation ADD COLUMN summary TEXT;
UPDATE eb_conversation SET summary = '' WHERE summary IS NULL;
