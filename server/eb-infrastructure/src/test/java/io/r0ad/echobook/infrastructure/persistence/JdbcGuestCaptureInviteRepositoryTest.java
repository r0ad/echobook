package io.r0ad.echobook.infrastructure.persistence;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import io.r0ad.echobook.domain.guest.GuestCaptureInvite;
import io.r0ad.echobook.domain.guest.GuestCaptureInviteSummary;
import java.sql.Timestamp;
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

  @Test
  void listsOnlyActiveInvitesOfOneBookNewestFirst() {
    repository.save(invite("hash-1"));
    repository.save(at("invite-2", "book-1", "hash-2", NOW.minusSeconds(10), NOW.plusSeconds(60)));
    repository.save(at("other", "book-2", "hash-3", NOW, NOW.plusSeconds(60)));
    repository.save(at("expired", "book-1", "hash-4", NOW.minusSeconds(60), NOW));
    repository.save(at("revoked", "book-1", "hash-revoked", NOW, NOW.plusSeconds(60)));
    repository.revoke("revoked", "book-1", NOW);

    assertThat(repository.findActiveByBookId("book-1", NOW))
        .extracting(GuestCaptureInviteSummary::id)
        .containsExactly("invite-1", "invite-2");
  }

  @Test
  void revokesOnlyAnActiveInviteOfTheSameBookAndDigestLookupIgnoresIt() {
    repository.save(invite("hash-1"));

    assertThat(repository.revoke("invite-1", "book-2", NOW)).isFalse();
    assertThat(repository.revoke("missing", "book-1", NOW)).isFalse();
    assertThat(repository.findByTokenHash("hash-1")).isPresent();

    assertThat(repository.revoke("invite-1", "book-1", NOW.plusSeconds(1))).isTrue();
    assertThat(repository.revoke("invite-1", "book-1", NOW.plusSeconds(2))).isFalse();
    assertThat(repository.findByTokenHash("hash-1")).isEmpty();
    assertThat(jdbc.sql("SELECT revoked_at FROM eb_guest_capture_invite WHERE id = 'invite-1'")
        .query(Timestamp.class).single().toInstant()).isEqualTo(NOW.plusSeconds(1));
  }

  @Test
  void cannotRevokeAnExpiredInvite() {
    repository.save(at("expired", "book-1", "hash", NOW.minusSeconds(60), NOW));

    assertThat(repository.revoke("expired", "book-1", NOW)).isFalse();
  }

  private static GuestCaptureInvite invite(String hash) {
    return new GuestCaptureInvite("invite-1", "book-1", hash, "owner", NOW, NOW.plusSeconds(30));
  }

  private static GuestCaptureInvite at(
      String id, String bookId, String hash, Instant createdAt, Instant expiresAt) {
    return new GuestCaptureInvite(id, bookId, hash, "owner", createdAt, expiresAt);
  }
}
