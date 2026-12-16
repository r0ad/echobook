// SPDX-FileCopyrightText: 2026 EchoBook contributors
// SPDX-License-Identifier: AGPL-3.0-or-later

package io.r0ad.echobook.common;

/**
 * 业务错误码。HTTP 状态与业务码分离：业务码稳定，HTTP 状态便于网关/客户端处理。
 */
public enum ErrorCode {
  OK("0", 200, "ok"),
  INVALID_REQUEST("EB-40000", 400, "请求格式不正确"),
  VALIDATION_FAILED("EB-40001", 400, "参数校验失败"),
  STORY_TOO_SHORT("EB-40002", 400, "讲述内容太短"),
  UNAUTHENTICATED("EB-40101", 401, "未识别到用户"),
  TOKEN_INVALID("EB-40102", 401, "登录已失效，请重新登录"),
  FORBIDDEN("EB-40301", 403, "没有执行此操作的权限"),
  ACCOUNT_PENDING_DELETION("EB-40302", 403, "账号处于注销冷静期，可输入邮箱和密码撤销注销"),
  ACCOUNT_DELETION_EXPIRED("EB-41001", 410, "账号注销冷静期已结束，无法恢复"),
  EMAIL_ALREADY_EXISTS("EB-40901", 409, "这个邮箱已经注册过了"),
  DRAFT_VERSION_CONFLICT("EB-40902", 409, "成稿已有更新版本，请重新载入"),
  FINAL_DRAFT_UNAVAILABLE("EB-40903", 409, "已确认的成稿暂不可用，请重新确认"),
  FACT_UNVERIFIED_PENDING("EB-40904", 409, "这一版还有未核对的事实，请逐条确认、更正或删去对应段落后再继续"),
  OUTLINE_VERSION_CONFLICT("EB-40905", 409, "目录已有更新版本，请重新载入"),
  NOT_FOUND("EB-40401", 404, "资源不存在"),
  PAYLOAD_TOO_LARGE("EB-41301", 413, "文件超过大小限制"),
  UNSUPPORTED_MEDIA("EB-41501", 415, "不支持的文件类型"),
  PREVIEW_REQUIRES_OUTLINE("EB-40402", 404, "先生成目录，再预览"),
  SERVICE_UNAVAILABLE_FONT("EB-50302", 503, "预览需要中文字体"),
  INTERNAL_ERROR("EB-50000", 500, "服务器开小差了，请稍后再试"),
  SERVICE_UNAVAILABLE("EB-50301", 503, "生成服务暂时不可用");

  private final String code;
  private final int httpStatus;
  private final String defaultMessage;

  ErrorCode(String code, int httpStatus, String defaultMessage) {
    this.code = code;
    this.httpStatus = httpStatus;
    this.defaultMessage = defaultMessage;
  }

  public String code() {
    return code;
  }

  public int httpStatus() {
    return httpStatus;
  }

  public String defaultMessage() {
    return defaultMessage;
  }
}
