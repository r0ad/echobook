package io.r0ad.echobook.infrastructure.config;

import io.r0ad.echobook.application.audit.AuditService;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/** 每日清理超过 180 天的安全审计事件。 */
@Component
public class AuditRetentionJob {

  private final AuditService audits;

  public AuditRetentionJob(AuditService audits) {
    this.audits = audits;
  }

  @Scheduled(cron = "${echobook.audit.retention-cron:0 20 3 * * *}")
  public void purgeExpired() {
    audits.purgeExpired();
  }
}
