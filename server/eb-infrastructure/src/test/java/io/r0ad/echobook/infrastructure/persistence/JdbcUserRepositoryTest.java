package io.r0ad.echobook.infrastructure.persistence;

import static org.assertj.core.api.Assertions.assertThat;

import io.r0ad.echobook.domain.user.AccountStatus;
import io.r0ad.echobook.domain.user.User;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.jdbc.datasource.DriverManagerDataSource;

class JdbcUserRepositoryTest {

  private static final Instant NOW = Instant.parse("2026-12-01T00:00:00Z");

  private static JdbcClient jdbc;
  private static JdbcUserRepository repository;

  @BeforeAll
  static void migrateSchema() {
    DriverManagerDataSource dataSource = new DriverManagerDataSource();
    dataSource.setUrl("jdbc:h2:mem:user_repo;MODE=MySQL;DB_CLOSE_DELAY=-1;DATABASE_TO_LOWER=TRUE");
    dataSource.setUsername("sa");
    dataSource.setPassword("");
    Flyway.configure().dataSource(dataSource).locations("classpath:db/migration").load().migrate();
    jdbc = JdbcClient.create(dataSource);
    repository = new JdbcUserRepository(jdbc);
  }

  @BeforeEach
  void cleanTables() {
    jdbc.sql("DELETE FROM eb_user").update();
  }

  @Test
  void savesAndReadsPasswordHash() {
    repository.save(new User("u1", "a@b.com", "演示", NOW, "hash-1"));

    User loaded = repository.findById("u1").orElseThrow();
    assertThat(loaded.passwordHash()).isEqualTo("hash-1");
    assertThat(repository.findByEmail("a@b.com").orElseThrow().displayName()).isEqualTo("演示");
  }

  @Test
  void legacyRowWithoutHashIsReadableButNotLoginable() {
    jdbc.sql("INSERT INTO eb_user (id,email,display_name,created_at) VALUES ('u2','c@d.com','旧账号',:t)")
        .param("t", java.sql.Timestamp.from(NOW))
        .update();

    User legacy = repository.findByEmail("c@d.com").orElseThrow();
    assertThat(legacy.passwordHash()).isNull();
    assertThat(legacy.hasPassword()).isFalse();
    assertThat(legacy.status()).isEqualTo(AccountStatus.ACTIVE);
  }

  @Test
  void persistsDeletionScheduleAndFindsOnlyDuePendingAccounts() {
    Instant requested = Instant.parse("2026-06-01T10:00:00Z");
    User due = new User("u1", "a@b.com", "演示", NOW, "hash-1").requestDeletion(requested);
    User future = new User("u2", "future@b.com", "未到期", NOW, "hash-2")
        .requestDeletion(requested.plusSeconds(60));
    User active = new User("u3", "active@b.com", "正常", NOW, "hash-3");
    repository.save(due);
    repository.save(future);
    repository.save(active);

    User loaded = repository.findById("u1").orElseThrow();
    assertThat(loaded.status()).isEqualTo(AccountStatus.PENDING_DELETION);
    assertThat(loaded.deletionRequestedAt()).isEqualTo(requested);
    assertThat(loaded.deletionDueAt()).isEqualTo(due.deletionDueAt());

    assertThat(repository.findDueForDeletion(due.deletionDueAt()))
        .extracting(User::id)
        .containsExactly("u1");
    assertThat(repository.findDueForDeletion(due.deletionDueAt().minusSeconds(1))).isEmpty();
    assertThat(repository.findDueForDeletion(due.deletionDueAt().plus(Duration.ofDays(2))))
        .extracting(User::id)
        .containsExactly("u1", "u2");

    repository.save(due.restore());
    assertThat(repository.findById("u1").orElseThrow().status()).isEqualTo(AccountStatus.ACTIVE);
    assertThat(repository.findById("u1").orElseThrow().deletionDueAt()).isNull();
    assertThat(repository.findDueForDeletion(due.deletionDueAt().plus(Duration.ofDays(2))))
        .extracting(User::id)
        .containsExactly("u2");
  }
}
