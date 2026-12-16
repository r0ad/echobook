package io.r0ad.echobook.infrastructure.persistence;

import io.r0ad.echobook.domain.book.BookInvite;
import io.r0ad.echobook.domain.book.BookInviteRepository;
import io.r0ad.echobook.domain.book.MemberRole;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.Optional;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

@Repository
public class JdbcBookInviteRepository implements BookInviteRepository {
  private final JdbcClient jdbc;

  public JdbcBookInviteRepository(JdbcClient jdbc) {
    this.jdbc = jdbc;
  }

  @Override
  public void save(BookInvite i) {
    jdbc.sql("INSERT INTO eb_book_invite (id, book_id, token_hash, role, created_by, created_at, expires_at, accepted_at, accepted_by) VALUES (:id, :bookId, :tokenHash, :role, :createdBy, :createdAt, :expiresAt, NULL, NULL)")
        .param("id", i.id()).param("bookId", i.bookId()).param("tokenHash", i.tokenHash())
        .param("role", i.role().name()).param("createdBy", i.createdBy())
        .param("createdAt", Timestamp.from(i.createdAt())).param("expiresAt", Timestamp.from(i.expiresAt()))
        .update();
  }

  @Override
  public Optional<BookInvite> findByTokenHash(String tokenHash) {
    return jdbc.sql("SELECT * FROM eb_book_invite WHERE token_hash = :hash")
        .param("hash", tokenHash).query(this::map).optional();
  }

  @Override
  public boolean markAccepted(String id, String userId, Instant now) {
    return jdbc.sql("UPDATE eb_book_invite SET accepted_at = :now, accepted_by = :user WHERE id = :id AND accepted_at IS NULL AND expires_at > :now")
        .param("now", Timestamp.from(now)).param("user", userId).param("id", id).update() == 1;
  }

  private BookInvite map(ResultSet rs, int rowNum) throws SQLException {
    Timestamp accepted = rs.getTimestamp("accepted_at");
    return new BookInvite(rs.getString("id"), rs.getString("book_id"), rs.getString("token_hash"),
        MemberRole.valueOf(rs.getString("role")), rs.getString("created_by"),
        rs.getTimestamp("created_at").toInstant(), rs.getTimestamp("expires_at").toInstant(),
        accepted == null ? null : accepted.toInstant(), rs.getString("accepted_by"));
  }
}
