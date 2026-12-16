package io.r0ad.echobook.domain.audit;

import java.time.Instant;
import java.util.List;

public interface AuditLogRepository {

  void append(AuditEvent event);

  /** 只返回当前用户自己发起的事件，或以其账号为目标的登录尝试，按时间倒序。 */
  List<AuditEvent> findVisibleTo(String userId, int limit);

  int deleteBefore(Instant cutoff);
}
