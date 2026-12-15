package io.r0ad.echobook.infrastructure.persistence;

import io.r0ad.echobook.domain.draft.FinalSource;
import io.r0ad.echobook.domain.draft.StoryConfirmation;
import io.r0ad.echobook.domain.draft.StoryConfirmationRepository;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

@Repository
public class JdbcStoryConfirmationRepository implements StoryConfirmationRepository {

  private static final String STORY_REVISION_CONSTRAINT =
      "uq_story_confirmation_story_revision";

  private final JdbcClient jdbc;

  public JdbcStoryConfirmationRepository(JdbcClient jdbc) {
    this.jdbc = jdbc;
  }

  @Override
  public Optional<StoryConfirmation> findLatestByStory(String storyId) {
    return jdbc.sql(
            """
            SELECT id, book_id, story_id, revision, source, draft_id, confirmed_by, confirmed_at
            FROM eb_story_confirmation
            WHERE story_id = :storyId
            ORDER BY revision DESC
            LIMIT 1
            """)
        .param("storyId", storyId)
        .query((rs, rowNum) -> mapConfirmation(rs))
        .optional();
  }

  @Override
  public List<StoryConfirmation> findLatestByBookId(String bookId) {
    return jdbc.sql(
            """
            SELECT c.id, c.book_id, c.story_id, c.revision, c.source, c.draft_id,
                   c.confirmed_by, c.confirmed_at
            FROM eb_story_confirmation c
            JOIN (
              SELECT story_id, MAX(revision) AS max_revision
              FROM eb_story_confirmation
              WHERE book_id = :bookId
              GROUP BY story_id
            ) latest
              ON latest.story_id = c.story_id
             AND latest.max_revision = c.revision
            WHERE c.book_id = :bookId
            ORDER BY c.story_id
            """)
        .param("bookId", bookId)
        .query((rs, rowNum) -> mapConfirmation(rs))
        .list();
  }

  @Override
  public boolean appendIfAbsent(StoryConfirmation confirmation) {
    try {
      jdbc.sql(
              """
              INSERT INTO eb_story_confirmation
                (id, book_id, story_id, revision, source, draft_id, confirmed_by, confirmed_at)
              VALUES
                (:id, :bookId, :storyId, :revision, :source, :draftId, :confirmedBy, :confirmedAt)
              """)
          .param("id", confirmation.id())
          .param("bookId", confirmation.bookId())
          .param("storyId", confirmation.storyId())
          .param("revision", confirmation.revision())
          .param("source", confirmation.source().name())
          .param("draftId", confirmation.draftId())
          .param("confirmedBy", confirmation.confirmedBy())
          .param("confirmedAt", Timestamp.from(confirmation.confirmedAt()))
          .update();
      return true;
    } catch (DuplicateKeyException exception) {
      if (isStoryRevisionConflict(exception)) {
        return false;
      }
      throw exception;
    }
  }

  private static boolean isStoryRevisionConflict(DuplicateKeyException exception) {
    for (Throwable cause = exception; cause != null; cause = cause.getCause()) {
      String message = cause.getMessage();
      if (message != null
          && message.toLowerCase(Locale.ROOT).contains(STORY_REVISION_CONSTRAINT)) {
        return true;
      }
    }
    return false;
  }

  private static StoryConfirmation mapConfirmation(ResultSet rs) throws SQLException {
    return new StoryConfirmation(
        rs.getString("id"),
        rs.getString("book_id"),
        rs.getString("story_id"),
        rs.getInt("revision"),
        FinalSource.valueOf(rs.getString("source")),
        rs.getString("draft_id"),
        rs.getString("confirmed_by"),
        rs.getTimestamp("confirmed_at").toInstant());
  }
}
