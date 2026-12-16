package io.r0ad.echobook.infrastructure.persistence;

import io.r0ad.echobook.domain.user.AccountDeletionRepository;
import io.r0ad.echobook.domain.user.AccountStatus;
import io.r0ad.echobook.domain.user.User;
import io.r0ad.echobook.domain.user.UserRepository;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.util.List;
import java.util.Optional;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

@Repository
public class JdbcUserRepository implements UserRepository, AccountDeletionRepository {

  private final JdbcClient jdbc;

  public JdbcUserRepository(JdbcClient jdbc) {
    this.jdbc = jdbc;
  }

  @Override
  public Optional<User> findById(String userId) {
    return jdbc.sql("SELECT * FROM eb_user WHERE id = :id")
        .param("id", userId)
        .query((rs, rowNum) -> map(rs))
        .optional();
  }

  @Override
  public Optional<User> findByEmail(String email) {
    return jdbc.sql("SELECT * FROM eb_user WHERE email = :email")
        .param("email", email)
        .query((rs, rowNum) -> map(rs))
        .optional();
  }

  @Override
  public void save(User user) {
    int updated = jdbc.sql("""
            UPDATE eb_user
               SET email = :email, display_name = :displayName, password_hash = :passwordHash,
                   status = :status, deletion_requested_at = :requestedAt,
                   deletion_due_at = :dueAt
             WHERE id = :id
            """)
        .param("id", user.id())
        .param("email", user.email())
        .param("displayName", user.displayName())
        .param("passwordHash", user.passwordHash())
        .param("status", user.status().code())
        .param("requestedAt", timestamp(user.deletionRequestedAt()))
        .param("dueAt", timestamp(user.deletionDueAt()))
        .update();
    if (updated > 0) {
      return;
    }
    jdbc.sql("""
            INSERT INTO eb_user (id, email, display_name, created_at, password_hash,
                                 status, deletion_requested_at, deletion_due_at)
            VALUES (:id, :email, :displayName, :createdAt, :passwordHash,
                    :status, :requestedAt, :dueAt)
            """)
        .param("id", user.id())
        .param("email", user.email())
        .param("displayName", user.displayName())
        .param("createdAt", Timestamp.from(user.createdAt()))
        .param("passwordHash", user.passwordHash())
        .param("status", user.status().code())
        .param("requestedAt", timestamp(user.deletionRequestedAt()))
        .param("dueAt", timestamp(user.deletionDueAt()))
        .update();
  }

  @Override
  public List<User> findDueForDeletion(java.time.Instant now) {
    return jdbc.sql("""
            SELECT * FROM eb_user
             WHERE status = :status AND deletion_due_at IS NOT NULL AND deletion_due_at <= :now
             ORDER BY deletion_due_at, id
            """)
        .param("status", AccountStatus.PENDING_DELETION.code())
        .param("now", Timestamp.from(now))
        .query((rs, rowNum) -> map(rs))
        .list();
  }

  private static User map(ResultSet rs) throws SQLException {
    return new User(
        rs.getString("id"),
        rs.getString("email"),
        rs.getString("display_name"),
        rs.getTimestamp("created_at").toInstant(),
        rs.getString("password_hash"),
        AccountStatus.fromCode(rs.getInt("status")),
        instant(rs.getTimestamp("deletion_requested_at")),
        instant(rs.getTimestamp("deletion_due_at")));
  }

  private static Timestamp timestamp(java.time.Instant instant) {
    return instant == null ? null : Timestamp.from(instant);
  }

  private static java.time.Instant instant(Timestamp timestamp) {
    return timestamp == null ? null : timestamp.toInstant();
  }
}
