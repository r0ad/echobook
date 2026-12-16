package io.r0ad.echobook.infrastructure.persistence;

import io.r0ad.echobook.domain.guest.GuestCaptureInvite;
import io.r0ad.echobook.domain.guest.GuestCaptureInviteRepository;
import java.sql.Timestamp;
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
    return jdbc.sql("SELECT * FROM eb_guest_capture_invite WHERE token_hash = :tokenHash")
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
}
