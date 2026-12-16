package io.r0ad.echobook.presentation.api;

import io.r0ad.echobook.domain.audit.AuditEvent;
import java.time.Instant;
import java.util.Map;

/** 用户可见的本人安全记录；不回传客户端 IP、User-Agent 或内部账号标识。 */
public record AuditLogView(long id, String action, String target, Map<String, String> detail, Instant createdAt) {

  public static AuditLogView of(AuditEvent event) {
    return new AuditLogView(
        event.id(), event.action(), event.target(), event.detail(), event.createdAt());
  }
}
