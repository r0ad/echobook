package io.r0ad.echobook.infrastructure.persistence;

import io.r0ad.echobook.domain.user.AccountDataPurger;
import java.util.List;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

/**
 * 无外键数据库上的账号级联清理。所有子查询在删除父行前执行；整个清理保持单事务。
 */
@Repository
public class JdbcAccountDataPurger implements AccountDataPurger {

  private static final String OWNED_BOOKS =
      "SELECT id FROM eb_book WHERE owner_id = :userId";
  private static final String OWNED_OR_AUTHORED_STORIES =
      "SELECT id FROM eb_story WHERE author_id = :userId OR book_id IN (" + OWNED_BOOKS + ")";

  private final JdbcClient jdbc;

  public JdbcAccountDataPurger(JdbcClient jdbc) {
    this.jdbc = jdbc;
  }

  @Override
  @Transactional
  public List<String> purge(String userId) {
    List<String> storageKeys = jdbc.sql(
            "SELECT storage_key FROM eb_asset WHERE uploader_id = :userId OR book_id IN ("
                + OWNED_BOOKS + ") ORDER BY storage_key")
        .param("userId", userId)
        .query(String.class)
        .list();

    delete("DELETE FROM eb_message WHERE conversation_id IN ("
        + "SELECT id FROM eb_conversation WHERE storyteller_id = :userId OR book_id IN ("
        + OWNED_BOOKS + "))", userId);
    delete("DELETE FROM eb_conversation WHERE storyteller_id = :userId OR book_id IN ("
        + OWNED_BOOKS + ")", userId);

    delete("DELETE FROM eb_draft_paragraph WHERE draft_id IN (SELECT id FROM eb_draft WHERE "
        + "book_id IN (" + OWNED_BOOKS + ") OR story_id IN (" + OWNED_OR_AUTHORED_STORIES + "))",
        userId);
    delete("DELETE FROM eb_draft WHERE book_id IN (" + OWNED_BOOKS
        + ") OR story_id IN (" + OWNED_OR_AUTHORED_STORIES + ")", userId);
    delete("DELETE FROM eb_memory WHERE book_id IN (" + OWNED_BOOKS
        + ") OR story_id IN (" + OWNED_OR_AUTHORED_STORIES + ")", userId);
    delete("DELETE FROM eb_story_confirmation WHERE book_id IN (" + OWNED_BOOKS
        + ") OR story_id IN (" + OWNED_OR_AUTHORED_STORIES
        + ") OR confirmed_by = :userId", userId);

    delete("DELETE FROM eb_outline_node WHERE book_id IN (" + OWNED_BOOKS + ")", userId);
    delete("DELETE FROM eb_outline_version WHERE book_id IN (" + OWNED_BOOKS + ")", userId);
    delete("DELETE FROM eb_asset WHERE uploader_id = :userId OR book_id IN ("
        + OWNED_BOOKS + ")", userId);
    delete("DELETE FROM eb_story WHERE author_id = :userId OR book_id IN ("
        + OWNED_BOOKS + ")", userId);
    delete("DELETE FROM eb_book_member WHERE user_id = :userId OR book_id IN ("
        + OWNED_BOOKS + ")", userId);
    delete("DELETE FROM eb_book WHERE owner_id = :userId", userId);
    delete("DELETE FROM eb_user WHERE id = :userId", userId);
    return storageKeys;
  }

  private void delete(String sql, String userId) {
    jdbc.sql(sql).param("userId", userId).update();
  }
}
