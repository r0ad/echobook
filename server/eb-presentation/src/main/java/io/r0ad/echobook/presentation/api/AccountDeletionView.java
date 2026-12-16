package io.r0ad.echobook.presentation.api;

import io.r0ad.echobook.domain.user.User;
import java.time.Instant;

/** 注销申请的公开回执，不含密码或个人资料。 */
public record AccountDeletionView(String status, Instant deletionRequestedAt, Instant deletionDueAt) {

  public static AccountDeletionView of(User user) {
    return new AccountDeletionView(
        user.status().name(), user.deletionRequestedAt(), user.deletionDueAt());
  }
}
