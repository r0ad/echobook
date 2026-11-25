package io.r0ad.echobook.common;

import java.util.Objects;

/**
 * 统一响应信封。{@code code} 为字符串，成功固定为 "0"，失败为 EB-xxxxx。
 */
public record ApiResponse<T>(String code, String message, T data, String requestId) {

  public static final String SUCCESS_CODE = "0";

  public ApiResponse {
    Objects.requireNonNull(code, "code");
    Objects.requireNonNull(message, "message");
  }

  public static <T> ApiResponse<T> ok(T data) {
    return new ApiResponse<>(SUCCESS_CODE, "ok", data, RequestContext.currentRequestId());
  }

  public static <T> ApiResponse<T> error(ErrorCode errorCode, String message) {
    String detail = (message == null || message.isBlank()) ? errorCode.defaultMessage() : message;
    return new ApiResponse<>(errorCode.code(), detail, null, RequestContext.currentRequestId());
  }

  public boolean success() {
    return SUCCESS_CODE.equals(code);
  }
}
