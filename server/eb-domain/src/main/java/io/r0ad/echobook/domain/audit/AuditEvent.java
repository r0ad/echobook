package io.r0ad.echobook.domain.audit;

import java.time.Instant;
import java.util.Map;

/** 一条不可由业务接口改写的安全审计事件。detail 仅存白名单化的非敏感元数据。 */
public record AuditEvent(
    long id,
    String actorId,
    String action,
    String target,
    String ip,
    String userAgent,
    Map<String, String> detail,
    Instant createdAt) {

  public AuditEvent {
    detail = detail == null ? Map.of() : Map.copyOf(detail);
  }
}
