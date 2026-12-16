package io.r0ad.echobook.bootstrap;

import io.r0ad.echobook.application.auth.AccountDeletionService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/** 到期账号的后台清理入口，独立运行且与 HTTP 请求生命周期解耦。 */
@Component
public class AccountDeletionScheduler {

  private static final Logger log = LoggerFactory.getLogger(AccountDeletionScheduler.class);

  private final AccountDeletionService deletionService;

  public AccountDeletionScheduler(AccountDeletionService deletionService) {
    this.deletionService = deletionService;
  }

  @Scheduled(cron = "${echobook.account-deletion.cron:0 15 * * * *}", zone = "UTC")
  public int run() {
    int purged = deletionService.purgeDueAccounts();
    log.info("到期账号清理完成：永久删除 {} 个账号", purged);
    return purged;
  }
}
