package io.r0ad.echobook.infrastructure.persistence;

import io.r0ad.echobook.domain.user.User;
import io.r0ad.echobook.domain.user.UserRepository;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.util.Optional;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

@Repository
public class JdbcUserRepository implements UserRepository {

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
               SET email = :email, display_name = :displayName, password_hash = :passwordHash
             WHERE id = :id
            """)
        .param("id", user.id())
        .param("email", user.email())
        .param("displayName", user.displayName())
        .param("passwordHash", user.passwordHash())
        .update();
    if (updated > 0) {
      return;
    }
    jdbc.sql("""
            INSERT INTO eb_user (id, email, display_name, created_at, password_hash)
            VALUES (:id, :email, :displayName, :createdAt, :passwordHash)
            """)
        .param("id", user.id())
        .param("email", user.email())
        .param("displayName", user.displayName())
        .param("createdAt", Timestamp.from(user.createdAt()))
        .param("passwordHash", user.passwordHash())
        .update();
  }

  private static User map(ResultSet rs) throws SQLException {
    return new User(
        rs.getString("id"),
        rs.getString("email"),
        rs.getString("display_name"),
        rs.getTimestamp("created_at").toInstant(),
        rs.getString("password_hash"));
  }
}
