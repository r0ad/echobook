package io.r0ad.echobook.infrastructure.persistence;

import io.r0ad.echobook.domain.share.ShareLink;
import io.r0ad.echobook.domain.share.ShareLinkRepository;
import io.r0ad.echobook.domain.share.SharedDraft;
import io.r0ad.echobook.domain.share.ShareLinkSummary;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

@Repository
public class JdbcShareLinkRepository implements ShareLinkRepository {
  private final JdbcClient jdbc;

  public JdbcShareLinkRepository(JdbcClient jdbc) {
    this.jdbc = jdbc;
  }

  @Override
  public void save(ShareLink link) {
    jdbc.sql("""
        INSERT INTO eb_share_link (id, book_id, draft_id, token_hash, created_at, expires_at)
        VALUES (:id, :bookId, :draftId, :tokenHash, :createdAt, :expiresAt)
        """)
        .param("id", link.id())
        .param("bookId", link.bookId())
        .param("draftId", link.draftId())
        .param("tokenHash", link.tokenHash())
        .param("createdAt", Timestamp.from(link.createdAt()))
        .param("expiresAt", Timestamp.from(link.expiresAt()))
        .update();
  }

  @Override
  public Optional<ShareLink> findByTokenHash(String tokenHash) {
    return jdbc.sql("""
        SELECT id, book_id, draft_id, token_hash, created_at, expires_at
        FROM eb_share_link WHERE token_hash = :hash AND revoked_at IS NULL
        """)
        .param("hash", tokenHash)
        .query((rs, row) -> new ShareLink(
            rs.getString("id"),
            rs.getString("book_id"),
            rs.getString("draft_id"),
            rs.getString("token_hash"),
            rs.getTimestamp("created_at").toInstant(),
            rs.getTimestamp("expires_at").toInstant()))
        .optional();
  }

  @Override
  public boolean revoke(String bookId, String id, Instant revokedAt) {
    return jdbc.sql("""
        UPDATE eb_share_link SET revoked_at = :revokedAt
        WHERE id = :id AND book_id = :bookId AND revoked_at IS NULL
        """)
        .param("revokedAt", Timestamp.from(revokedAt))
        .param("id", id)
        .param("bookId", bookId)
        .update() == 1;
  }

  @Override
  public List<ShareLinkSummary> listByBook(String bookId) {
    return jdbc.sql("""
        SELECT s.id, s.draft_id, d.title AS draft_title, s.created_at, s.expires_at, s.revoked_at
        FROM eb_share_link s LEFT JOIN eb_draft d ON d.id = s.draft_id AND d.book_id = s.book_id
        WHERE s.book_id = :bookId ORDER BY s.created_at DESC, s.id
        """)
        .param("bookId", bookId)
        .query((rs, row) -> new ShareLinkSummary(
            rs.getString("id"),
            rs.getString("draft_id"),
            rs.getString("draft_title") == null ? "已移除的成稿" : rs.getString("draft_title"),
            rs.getTimestamp("created_at").toInstant(),
            rs.getTimestamp("expires_at").toInstant(),
            rs.getTimestamp("revoked_at") == null ? null : rs.getTimestamp("revoked_at").toInstant()))
        .list();
  }

  @Override
  public Optional<SharedDraft> readDraft(String bookId, String draftId) {
    Optional<Titles> titles = jdbc.sql("""
        SELECT b.title AS book_title, d.title AS draft_title
        FROM eb_draft d JOIN eb_book b ON b.id = d.book_id
        WHERE d.id = :draftId AND d.book_id = :bookId
        """)
        .param("draftId", draftId)
        .param("bookId", bookId)
        .query((rs, row) -> new Titles(rs.getString("book_title"), rs.getString("draft_title")))
        .optional();
    if (titles.isEmpty()) {
      return Optional.empty();
    }
    List<String> paragraphs = jdbc.sql("""
        SELECT paragraph_text FROM eb_draft_paragraph
        WHERE draft_id = :draftId ORDER BY order_no
        """)
        .param("draftId", draftId)
        .query(String.class)
        .list();
    Titles found = titles.get();
    return Optional.of(new SharedDraft(found.bookTitle(), found.draftTitle(), List.copyOf(paragraphs)));
  }

  private record Titles(String bookTitle, String draftTitle) {}
}
