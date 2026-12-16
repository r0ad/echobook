package io.r0ad.echobook.domain.user;

/** 账号生命周期状态；数据库以数字编码保存，未知值不得默认为正常。 */
public enum AccountStatus {
  ACTIVE(1),
  DISABLED(2),
  PENDING_DELETION(3);

  private final int code;

  AccountStatus(int code) {
    this.code = code;
  }

  public int code() {
    return code;
  }

  public static AccountStatus fromCode(Integer code) {
    if (code == null) {
      return ACTIVE;
    }
    for (AccountStatus status : values()) {
      if (status.code == code) {
        return status;
      }
    }
    throw new IllegalStateException("未知账号状态: " + code);
  }
}
