package io.r0ad.echobook.common;

/**
 * 当前请求的 requestId。由 presentation 层的 Filter 写入并在请求结束时清理。
 */
public final class RequestContext {

  private static final ThreadLocal<String> REQUEST_ID = new ThreadLocal<>();
  private static final ThreadLocal<String> USER_ID = new ThreadLocal<>();

  private RequestContext() {
  }

  public static void setRequestId(String requestId) {
    REQUEST_ID.set(requestId);
  }

  public static String currentRequestId() {
    String value = REQUEST_ID.get();
    return value == null ? "" : value;
  }

  public static void setUserId(String userId) {
    USER_ID.set(userId);
  }

  public static String currentUserId() {
    return USER_ID.get();
  }

  public static void clear() {
    REQUEST_ID.remove();
    USER_ID.remove();
  }
}
