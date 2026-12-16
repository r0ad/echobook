package io.r0ad.echobook.application.audit;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import io.r0ad.echobook.domain.audit.AuditEvent;
import io.r0ad.echobook.domain.audit.AuditLogRepository;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

class AuditServiceTest {

  private static final Instant NOW = Instant.parse("2026-12-16T08:00:00Z");
  private final InMemoryAuditRepository repository = new InMemoryAuditRepository();
  private final AuditService service =
      new AuditService(repository, Clock.fixed(NOW, ZoneOffset.UTC));

  @Test
  void recordsBoundedMetadataWithoutCallerIdentityOrSecrets() {
    service.record(
        "auth.login_failed",
        null,
        "account:unknown",
        "192.0.2.1",
        "A".repeat(400),
        Map.of("reason", "invalid_credentials"));

    AuditEvent event = repository.events.get(0);
    assertThat(event.createdAt()).isEqualTo(NOW);
    assertThat(event.action()).isEqualTo("auth.login_failed");
    assertThat(event.actorId()).isNull();
    assertThat(event.userAgent()).hasSize(255);
    assertThat(event.detail()).containsExactlyEntriesOf(Map.of("reason", "invalid_credentials"));
  }

  @Test
  void rejectsUnknownActionNames() {
    assertThatThrownBy(
            () -> service.record("LOGIN alice@example.com", "u1", "user:u1", null, null, Map.of()))
        .isInstanceOf(IllegalArgumentException.class);
    assertThat(repository.events).isEmpty();
  }

  @Test
  void listsAtMostOneHundredEventsForCurrentUser() {
    service.record("auth.login_succeeded", "u1", "user:u1", null, null, Map.of());

    assertThat(service.listVisibleTo("u1", 500)).hasSize(1);
    assertThat(repository.lastLimit).isEqualTo(100);
    assertThat(service.listVisibleTo("u1", 0)).hasSize(1);
    assertThat(repository.lastLimit).isEqualTo(1);
  }

  @Test
  void purgeUsesOneHundredEightyDayRetention() {
    assertThat(service.purgeExpired()).isEqualTo(2);
    assertThat(repository.cutoff).isEqualTo(NOW.minus(Duration.ofDays(180)));
  }

  private static final class InMemoryAuditRepository implements AuditLogRepository {
    private final List<AuditEvent> events = new ArrayList<>();
    private int lastLimit;
    private Instant cutoff;

    @Override
    public void append(AuditEvent event) {
      events.add(event);
    }

    @Override
    public List<AuditEvent> findVisibleTo(String userId, int limit) {
      lastLimit = limit;
      return events.stream()
          .filter(e -> userId.equals(e.actorId()) || ("user:" + userId).equals(e.target()))
          .limit(limit)
          .toList();
    }

    @Override
    public int deleteBefore(Instant cutoff) {
      this.cutoff = cutoff;
      return 2;
    }
  }
}
