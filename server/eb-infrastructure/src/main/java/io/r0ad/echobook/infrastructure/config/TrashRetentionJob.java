package io.r0ad.echobook.infrastructure.config;

import io.r0ad.echobook.application.book.BookLifecycleService;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/** 定期清除超过 30 天保留期的回收站书籍；首次运行延迟一小时，避免启动时争抢资源。 */
@Component
public class TrashRetentionJob {

  private final BookLifecycleService lifecycle;

  public TrashRetentionJob(BookLifecycleService lifecycle) {
    this.lifecycle = lifecycle;
  }

  @Scheduled(
      initialDelayString = "${echobook.trash.cleanup-initial-delay:PT1H}",
      fixedDelayString = "${echobook.trash.cleanup-interval:PT24H}")
  public void purgeExpired() {
    lifecycle.purgeExpired();
  }
}
