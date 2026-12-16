package io.r0ad.echobook.infrastructure.persistence;

import io.r0ad.echobook.domain.guest.GuestCaptureInvite;
import io.r0ad.echobook.domain.guest.GuestCaptureInviteRepository;
import io.r0ad.echobook.domain.guest.GuestCaptureInviteSummary;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

@Repository
public class JdbcGuestCaptureInviteRepository implements GuestCaptureInviteRepository {

  private final JdbcClient jdbc;

  public JdbcGuestCaptureInviteRepository(JdbcClient jdbc) {
    this.jdbc = jdbc;
  }

  @Override
  public void save(GuestCaptureInvite invite) {
    jdbc.sql("""
            INSERT INTO eb_guest_capture_invite
              (id, book_id, token_hash, created_by, created_at, expires_at)
            VALUES (:id, :bookId, :tokenHash, :createdBy, :createdAt, :expiresAt)
            """)
        .param("id", invite.id())
        .param("bookId", invite.bookId())
        .param("tokenHash", invite.tokenHash())
        .param("createdBy", invite.createdBy())
        .param("createdAt", Timestamp.from(invite.createdAt()))
        .param("expiresAt", Timestamp.from(invite.expiresAt()))
        .update();
  }

  @Override
  public Optional<GuestCaptureInvite> findByTokenHash(String tokenHash) {
    return jdbc.sql("""
            SELECT * FROM eb_guest_capture_invite
            WHERE token_hash = :tokenHash AND revoked_at IS NULL
            """)
        .param("tokenHash", tokenHash)
        .query((rs, rowNum) -> new GuestCaptureInvite(
            rs.getString("id"),
            rs.getString("book_id"),
            rs.getString("token_hash"),
            rs.getString("created_by"),
            rs.getTimestamp("created_at").toInstant(),
            rs.getTimestamp("expires_at").toInstant()))
        .optional();
  }

  @Override
  public List<GuestCaptureInviteSummary> findActiveByBookId(String bookId, Instant now) {
    return jdbc.sql("""
            SELECT id, created_at, expires_at FROM eb_guest_capture_invite
            WHERE book_id = :bookId AND revoked_at IS NULL AND expires_at > :now
            ORDER BY created_at DESC, id DESC
            """)
        .param("bookId", bookId)
        .param("now", Timestamp.from(now))
        .query((rs, rowNum) -> new GuestCaptureInviteSummary(
            rs.getString("id"),
            rs.getTimestamp("created_at").toInstant(),
            rs.getTimestamp("expires_at").toInstant()))
        .list();
  }

  @Override
  public boolean revoke(String id, String bookId, Instant now) {
    return jdbc.sql("""
            UPDATE eb_guest_capture_invite SET revoked_at = :now
            WHERE id = :id AND book_id = :bookId AND revoked_at IS NULL AND expires_at > :now
            """)
        .param("id", id)
        .param("bookId", bookId)
        .param("now", Timestamp.from(now))
        .update() == 1;
  }
}
