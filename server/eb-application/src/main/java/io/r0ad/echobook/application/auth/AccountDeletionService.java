package io.r0ad.echobook.application.auth;

import io.r0ad.echobook.domain.asset.AssetStorage;
import io.r0ad.echobook.domain.user.AccountDataPurger;
import io.r0ad.echobook.domain.user.AccountDeletionRepository;
import io.r0ad.echobook.domain.user.User;
import java.time.Clock;
import java.util.List;

/** 到期注销批处理：数据库事务提交后再删除磁盘照片。 */
public class AccountDeletionService {

  private final AccountDeletionRepository users;
  private final AccountDataPurger purger;
  private final AssetStorage storage;
  private final Clock clock;

  public AccountDeletionService(
      AccountDeletionRepository users,
      AccountDataPurger purger,
      AssetStorage storage,
      Clock clock) {
    this.users = users;
    this.purger = purger;
    this.storage = storage;
    this.clock = clock;
  }

  /** 每次只处理调用时刻已到期的待注销账号，返回本次永久清理的账号数量。 */
  public int purgeDueAccounts() {
    List<User> due = users.findDueForDeletion(clock.instant());
    for (User user : due) {
      List<String> storageKeys = purger.purge(user.id());
      for (String key : storageKeys) {
        storage.delete(key);
      }
    }
    return due.size();
  }
}
