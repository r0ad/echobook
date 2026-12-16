package io.r0ad.echobook.domain.user;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.Duration;
import java.time.Instant;
import org.junit.jupiter.api.Test;

class UserAccountDeletionTest {

  private static final Instant CREATED = Instant.parse("2026-01-01T00:00:00Z");
  private static final Instant NOW = Instant.parse("2026-06-01T10:00:00Z");

  private static User active() {
    return new User("u1", "alice@example.com", "Alice", CREATED, "hash");
  }

  @Test
  void newAndLegacyUsersAreActiveWithoutDeletionSchedule() {
    User user = active();
    assertThat(user.status()).isEqualTo(AccountStatus.ACTIVE);
    assertThat(user.isActive()).isTrue();
    assertThat(user.deletionRequestedAt()).isNull();
    assertThat(user.deletionDueAt()).isNull();
    assertThat(user.withPasswordHash("new-hash").status()).isEqualTo(AccountStatus.ACTIVE);
  }

  @Test
  void requestingDeletionStartsExactlyThirtyDayCoolingOff() {
    User closed = active().requestDeletion(NOW);

    assertThat(closed.status()).isEqualTo(AccountStatus.PENDING_DELETION);
    assertThat(closed.isActive()).isFalse();
    assertThat(closed.deletionRequestedAt()).isEqualTo(NOW);
    assertThat(closed.deletionDueAt()).isEqualTo(NOW.plus(Duration.ofDays(30)));
    assertThat(Duration.between(closed.deletionRequestedAt(), closed.deletionDueAt()))
        .isEqualTo(Duration.ofDays(30));
    assertThat(closed.id()).isEqualTo("u1");
    assertThat(closed.passwordHash()).isEqualTo("hash");
  }

  @Test
  void restoredUserIsActiveAndKeepsCredentials() {
    User restored = active().requestDeletion(NOW).restore();

    assertThat(restored.status()).isEqualTo(AccountStatus.ACTIVE);
    assertThat(restored.isActive()).isTrue();
    assertThat(restored.deletionRequestedAt()).isNull();
    assertThat(restored.deletionDueAt()).isNull();
    assertThat(restored.passwordHash()).isEqualTo("hash");
    assertThat(restored.email()).isEqualTo("alice@example.com");
  }

  @Test
  void nonActiveAccountCannotStartAnotherDeletion() {
    assertThatThrownBy(() -> active().requestDeletion(NOW).requestDeletion(NOW))
        .isInstanceOf(IllegalStateException.class);
  }
}
