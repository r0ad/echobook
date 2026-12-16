package io.r0ad.echobook.infrastructure.persistence;

import io.r0ad.echobook.domain.story.Story;
import io.r0ad.echobook.domain.story.StoryRepository;
import io.r0ad.echobook.domain.story.StoryStatus;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.util.List;
import java.util.Optional;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

@Repository
public class JdbcStoryRepository implements StoryRepository {

  private final JdbcClient jdbc;

  public JdbcStoryRepository(JdbcClient jdbc) {
    this.jdbc = jdbc;
  }

  @Override
  public void save(Story story) {
    save(story, null);
  }

  @Override
  public void save(Story story, String idempotencyKey) {
    jdbc.sql("""
            INSERT INTO eb_story (id, book_id, author_id, content, status, word_count, created_at, updated_at, idempotency_key)
            VALUES (:id, :bookId, :authorId, :content, :status, :wordCount, :createdAt, :updatedAt, :idempotencyKey)
            """)
        .param("id", story.id())
        .param("bookId", story.bookId())
        .param("authorId", story.authorId())
        .param("content", story.content())
        .param("status", story.status().name())
        .param("wordCount", story.wordCount())
        .param("createdAt", Timestamp.from(story.createdAt()))
        .param("updatedAt", Timestamp.from(story.updatedAt()))
        .param("idempotencyKey", idempotencyKey)
        .update();
  }

  @Override
  public Optional<Story> findByIdempotencyKey(
      String bookId, String authorId, String idempotencyKey) {
    return jdbc.sql("""
            SELECT * FROM eb_story
            WHERE book_id = :bookId AND author_id = :authorId AND idempotency_key = :key
            """)
        .param("bookId", bookId)
        .param("authorId", authorId)
        .param("key", idempotencyKey)
        .query((rs, rowNum) -> map(rs))
        .optional();
  }

  @Override
  public Optional<Story> findById(String storyId) {
    return jdbc.sql("SELECT * FROM eb_story WHERE id = :id")
        .param("id", storyId)
        .query((rs, rowNum) -> map(rs))
        .optional();
  }

  @Override
  public List<Story> findByBookId(String bookId) {
    return jdbc.sql("SELECT * FROM eb_story WHERE book_id = :bookId ORDER BY created_at ASC")
        .param("bookId", bookId)
        .query((rs, rowNum) -> map(rs))
        .list();
  }

  private static Story map(ResultSet rs) throws SQLException {
    return new Story(
        rs.getString("id"),
        rs.getString("book_id"),
        rs.getString("author_id"),
        rs.getString("content"),
        StoryStatus.valueOf(rs.getString("status")),
        rs.getInt("word_count"),
        rs.getTimestamp("created_at").toInstant(),
        rs.getTimestamp("updated_at").toInstant());
  }
}
