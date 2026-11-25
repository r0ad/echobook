package io.r0ad.echobook.infrastructure.persistence;

import io.r0ad.echobook.domain.draft.Draft;
import io.r0ad.echobook.domain.draft.DraftParagraph;
import io.r0ad.echobook.domain.draft.DraftRepository;
import io.r0ad.echobook.domain.draft.DraftStatus;
import io.r0ad.echobook.domain.draft.DraftWithParagraphs;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.util.List;
import java.util.Optional;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

@Repository
public class JdbcDraftRepository implements DraftRepository {

  private final JdbcClient jdbc;

  public JdbcDraftRepository(JdbcClient jdbc) {
    this.jdbc = jdbc;
  }

  @Override
  public void save(Draft draft, List<DraftParagraph> paragraphs) {
    jdbc.sql(
            """
            INSERT INTO eb_draft (id, book_id, story_id, version, title, status, generated_by,
                                  created_at)
            VALUES (:id, :bookId, :storyId, :version, :title, :status, :generatedBy, :createdAt)
            """)
        .param("id", draft.id())
        .param("bookId", draft.bookId())
        .param("storyId", draft.storyId())
        .param("version", draft.version())
        .param("title", draft.title())
        .param("status", draft.status().name())
        .param("generatedBy", draft.generatedBy())
        .param("createdAt", Timestamp.from(draft.createdAt()))
        .update();
    for (DraftParagraph paragraph : paragraphs) {
      jdbc.sql(
              """
              INSERT INTO eb_draft_paragraph (id, draft_id, order_no, paragraph_text, source_quote,
                                              needs_confirmation, created_at)
              VALUES (:id, :draftId, :orderNo, :text, :quote, :needsConfirmation, :createdAt)
              """)
          .param("id", paragraph.id())
          .param("draftId", paragraph.draftId())
          .param("orderNo", paragraph.orderNo())
          .param("text", paragraph.text())
          .param("quote", paragraph.sourceQuote())
          .param("needsConfirmation", paragraph.needsConfirmation())
          .param("createdAt", Timestamp.from(paragraph.createdAt()))
          .update();
    }
  }

  @Override
  public Optional<DraftWithParagraphs> findById(String draftId) {
    return jdbc.sql("SELECT * FROM eb_draft WHERE id = :id")
        .param("id", draftId)
        .query((rs, rowNum) -> mapDraft(rs))
        .optional()
        .map(draft -> new DraftWithParagraphs(draft, paragraphsOf(draftId)));
  }

  @Override
  public List<Draft> listByStory(String storyId) {
    return jdbc.sql(
            "SELECT * FROM eb_draft WHERE story_id = :storyId ORDER BY version DESC")
        .param("storyId", storyId)
        .query((rs, rowNum) -> mapDraft(rs))
        .list();
  }

  @Override
  public int nextVersion(String storyId) {
    Integer max =
        jdbc.sql("SELECT MAX(version) FROM eb_draft WHERE story_id = :storyId")
            .param("storyId", storyId)
            .query(Integer.class)
            .optional()
            .orElse(null);
    return (max == null ? 0 : max) + 1;
  }

  private List<DraftParagraph> paragraphsOf(String draftId) {
    return jdbc.sql(
            "SELECT * FROM eb_draft_paragraph WHERE draft_id = :draftId ORDER BY order_no")
        .param("draftId", draftId)
        .query((rs, rowNum) -> mapParagraph(rs))
        .list();
  }

  private static Draft mapDraft(ResultSet rs) throws SQLException {
    return new Draft(
        rs.getString("id"),
        rs.getString("book_id"),
        rs.getString("story_id"),
        rs.getInt("version"),
        rs.getString("title"),
        DraftStatus.valueOf(rs.getString("status")),
        rs.getString("generated_by"),
        rs.getTimestamp("created_at").toInstant());
  }

  private static DraftParagraph mapParagraph(ResultSet rs) throws SQLException {
    return new DraftParagraph(
        rs.getString("id"),
        rs.getString("draft_id"),
        rs.getInt("order_no"),
        rs.getString("paragraph_text"),
        rs.getString("source_quote"),
        rs.getBoolean("needs_confirmation"),
        rs.getTimestamp("created_at").toInstant());
  }
}
