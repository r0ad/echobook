package io.r0ad.echobook.infrastructure.persistence;

import io.r0ad.echobook.domain.audit.AuditEvent;
import io.r0ad.echobook.domain.audit.AuditLogRepository;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;
import tools.jackson.core.type.TypeReference;
import tools.jackson.databind.ObjectMapper;

@Repository
public class JdbcAuditLogRepository implements AuditLogRepository {

  private static final TypeReference<Map<String, String>> DETAIL_TYPE = new TypeReference<>() {};

  private final JdbcClient jdbc;
  private final ObjectMapper json;

  public JdbcAuditLogRepository(JdbcClient jdbc, ObjectMapper json) {
    this.jdbc = jdbc;
    this.json = json;
  }

  @Override
  public void append(AuditEvent event) {
    jdbc.sql("""
            INSERT INTO eb_audit_log (actor_id, action, target, ip, ua, detail, created_at)
            VALUES (:actorId, :action, :target, :ip, :ua, :detail, :createdAt)
            """)
        .param("actorId", event.actorId())
        .param("action", event.action())
        .param("target", event.target())
        .param("ip", event.ip())
        .param("ua", event.userAgent())
        .param("detail", json.writeValueAsString(event.detail()))
        .param("createdAt", Timestamp.from(event.createdAt()))
        .update();
  }

  @Override
  public List<AuditEvent> findVisibleTo(String userId, int limit) {
    return jdbc.sql("""
            SELECT id, actor_id, action, target, ip, ua, detail, created_at
            FROM eb_audit_log
            WHERE actor_id = :userId OR target = :target
            ORDER BY created_at DESC, id DESC
            LIMIT :limit
            """)
        .param("userId", userId)
        .param("target", "user:" + userId)
        .param("limit", limit)
        .query((rs, rowNum) -> map(rs))
        .list();
  }

  @Override
  public int deleteBefore(Instant cutoff) {
    return jdbc.sql("DELETE FROM eb_audit_log WHERE created_at < :cutoff")
        .param("cutoff", Timestamp.from(cutoff))
        .update();
  }

  private AuditEvent map(ResultSet rs) throws SQLException {
    String detail = rs.getString("detail");
    // H2 的 JSON 列会把 JSON 对象再包成 JSON 字符串；MySQL 原生返回对象文本。
    if (detail != null && detail.stripLeading().startsWith("\"")) {
      detail = json.readValue(detail, String.class);
    }
    return new AuditEvent(
        rs.getLong("id"),
        rs.getString("actor_id"),
        rs.getString("action"),
        rs.getString("target"),
        rs.getString("ip"),
        rs.getString("ua"),
        detail == null ? Map.of() : json.readValue(detail, DETAIL_TYPE),
        rs.getTimestamp("created_at").toInstant());
  }
}
