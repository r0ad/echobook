package io.r0ad.echobook.application.audit;

import io.r0ad.echobook.domain.audit.AuditEvent;
import io.r0ad.echobook.domain.audit.AuditLogRepository;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.regex.Pattern;

/** 写入与查询安全审计。仅记录动作和必要元数据，不接收密码、令牌、邮箱或正文。 */
public class AuditService {

  public static final Duration RETENTION = Duration.ofDays(180);
  private static final Pattern ACTION = Pattern.compile("[a-z][a-z0-9_.]{2,59}");

  private final AuditLogRepository repository;
  private final Clock clock;

  public AuditService(AuditLogRepository repository, Clock clock) {
    this.repository = Objects.requireNonNull(repository);
    this.clock = Objects.requireNonNull(clock);
  }

  public void record(
      String action,
      String actorId,
      String target,
      String ip,
      String userAgent,
      Map<String, String> detail) {
    if (action == null || !ACTION.matcher(action).matches()) {
      throw new IllegalArgumentException("invalid audit action");
    }
    repository.append(new AuditEvent(
        0,
        truncate(blankToNull(actorId), 64),
        action,
        truncate(target, 120),
        truncate(blankToNull(ip), 45),
        truncate(blankToNull(userAgent), 255),
        detail,
        Instant.now(clock)));
  }

  public List<AuditEvent> listVisibleTo(String userId, int limit) {
    if (userId == null || userId.isBlank()) {
      throw new IllegalArgumentException("userId is required");
    }
    return repository.findVisibleTo(userId, Math.max(1, Math.min(limit, 100)));
  }

  public int purgeExpired() {
    return repository.deleteBefore(Instant.now(clock).minus(RETENTION));
  }

  private static String blankToNull(String value) {
    return value == null || value.isBlank() ? null : value;
  }

  private static String truncate(String value, int max) {
    if (value == null) {
      return null;
    }
    return value.length() <= max ? value : value.substring(0, max);
  }
}
