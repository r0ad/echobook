package io.r0ad.echobook.domain.user;

import java.time.Instant;
import java.util.List;

/** 为到期清理查询待注销账号。 */
public interface AccountDeletionRepository {

  /** 返回已到到期时间（含等于）的待注销账号，按到期时间升序。 */
  List<User> findDueForDeletion(Instant now);
}
