package io.r0ad.echobook.application.auth;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import io.r0ad.echobook.domain.asset.AssetStorage;
import io.r0ad.echobook.domain.user.AccountDataPurger;
import io.r0ad.echobook.domain.user.AccountDeletionRepository;
import io.r0ad.echobook.domain.user.AccountStatus;
import io.r0ad.echobook.domain.user.User;
import java.io.UncheckedIOException;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.junit.jupiter.api.Test;

class AccountDeletionServiceTest {

  private static final Instant NOW = Instant.parse("2026-12-16T10:00:00Z");

  @Test
  void purgesAllDueAccountsAndDeletesFilesAfterDatabasePurgeReturns() {
    User due1 = pending("u1", NOW);
    User due2 = pending("u2", NOW.minusSeconds(30));
    List<String> events = new ArrayList<>();
    AccountDeletionRepository users = new DueAccounts(Map.of("u1", due1, "u2", due2));
    AccountDeletionService service =
        new AccountDeletionService(
            users,
            userId -> {
              events.add("purge:" + userId);
              return List.of(userId + "/photo1.jpg", userId + "/photo2.jpg");
            },
            recordingStorage(events),
            Clock.fixed(NOW, ZoneOffset.UTC));

    assertThat(service.purgeDueAccounts()).isEqualTo(2);
    assertThat(events)
        .containsExactly(
            "purge:u2",
            "delete:u2/photo1.jpg",
            "delete:u2/photo2.jpg",
            "purge:u1",
            "delete:u1/photo1.jpg",
            "delete:u1/photo2.jpg");
  }

  @Test
  void doesNothingWhenNoAccountIsDue() {
    List<String> events = new ArrayList<>();
    AccountDeletionService service =
        new AccountDeletionService(
            new DueAccounts(Map.of()),
            userId -> {
              events.add("purge:" + userId);
              return List.of();
            },
            recordingStorage(events),
            Clock.fixed(NOW, ZoneOffset.UTC));

    assertThat(service.purgeDueAccounts()).isZero();
    assertThat(events).isEmpty();
  }

  @Test
  void fileDeletionFailurePropagatesAfterDatabasePurge() {
    List<String> purged = new ArrayList<>();
    AccountDeletionService service =
        new AccountDeletionService(
            new DueAccounts(Map.of("u1", pending("u1", NOW))),
            userId -> {
              purged.add(userId);
              return List.of("u1/photo.jpg");
            },
            new AssetStorage() {
              @Override public String store(String b, String a, String e, byte[] c) { return ""; }
              @Override public byte[] load(String key) { return null; }
              @Override public boolean exists(String key) { return true; }
              @Override public void delete(String key) {
                throw new UncheckedIOException(new java.io.IOException("disk unavailable"));
              }
            },
            Clock.fixed(NOW, ZoneOffset.UTC));

    assertThatThrownBy(service::purgeDueAccounts).isInstanceOf(UncheckedIOException.class);
    assertThat(purged).containsExactly("u1");
  }

  private static User pending(String id, Instant requestedAt) {
    return new User(id, id + "@echobook.local", id, NOW.minusSeconds(100), "hash")
        .requestDeletion(requestedAt.minus(User.DELETION_COOLING_OFF_DAYS, java.time.temporal.ChronoUnit.DAYS));
  }

  private static AssetStorage recordingStorage(List<String> events) {
    return new AssetStorage() {
      @Override public String store(String b, String a, String e, byte[] c) { return ""; }
      @Override public byte[] load(String key) { return null; }
      @Override public boolean exists(String key) { return true; }
      @Override public void delete(String key) { events.add("delete:" + key); }
    };
  }

  private static final class DueAccounts implements AccountDeletionRepository {
    private final Map<String, User> accounts;

    DueAccounts(Map<String, User> accounts) { this.accounts = accounts; }

    @Override
    public List<User> findDueForDeletion(Instant now) {
      return accounts.values().stream()
          .filter(user -> user.status() == AccountStatus.PENDING_DELETION)
          .filter(user -> !user.deletionDueAt().isAfter(now))
          .sorted((a, b) -> {
            int byTime = a.deletionDueAt().compareTo(b.deletionDueAt());
            return byTime != 0 ? byTime : a.id().compareTo(b.id());
          })
          .toList();
    }

  }
}
