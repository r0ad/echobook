package io.r0ad.echobook.infrastructure.persistence;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import io.r0ad.echobook.domain.guest.GuestCaptureInvite;
import java.time.Instant;
import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.jdbc.datasource.DriverManagerDataSource;

class JdbcGuestCaptureInviteRepositoryTest {

  private static final Instant NOW = Instant.parse("2026-12-16T08:00:00Z");
  private static JdbcClient jdbc;
  private static JdbcGuestCaptureInviteRepository repository;

  @BeforeAll
  static void migrateSchema() {
    DriverManagerDataSource dataSource = new DriverManagerDataSource();
    dataSource.setUrl("jdbc:h2:mem:guest_repo;MODE=MySQL;DB_CLOSE_DELAY=-1;DATABASE_TO_LOWER=TRUE");
    dataSource.setUsername("sa");
    dataSource.setPassword("");
    Flyway.configure().dataSource(dataSource).locations("classpath:db/migration").load().migrate();
    jdbc = JdbcClient.create(dataSource);
    repository = new JdbcGuestCaptureInviteRepository(jdbc);
  }

  @BeforeEach
  void cleanTable() {
    jdbc.sql("DELETE FROM eb_guest_capture_invite").update();
  }

  @Test
  void savesDigestAndReadsItBackByExactDigest() {
    GuestCaptureInvite invite = invite("hash-1");
    repository.save(invite);

    GuestCaptureInvite loaded = repository.findByTokenHash("hash-1").orElseThrow();
    assertThat(loaded).isEqualTo(invite);
    assertThat(repository.findByTokenHash("hash-2")).isEmpty();
    assertThat(jdbc.sql("SELECT COUNT(*) FROM eb_guest_capture_invite WHERE token_hash = :hash")
        .param("hash", invite.tokenHash()).query(Integer.class).single()).isEqualTo(1);
  }

  @Test
  void digestIsUnique() {
    repository.save(invite("same"));

    assertThatThrownBy(() -> repository.save(new GuestCaptureInvite(
        "other", "book-2", "same", "owner", NOW, NOW.plusSeconds(30))))
        .isInstanceOf(DuplicateKeyException.class);
  }

  private static GuestCaptureInvite invite(String hash) {
    return new GuestCaptureInvite("invite-1", "book-1", hash, "owner", NOW, NOW.plusSeconds(30));
  }
}
