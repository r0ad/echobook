package io.r0ad.echobook.infrastructure.ai;

/** 模型不可用（超时、HTTP 失败、空回复、响应无法解析）。上层据类型决定降级方式。 */
public class AiUnavailableException extends RuntimeException {

  public AiUnavailableException(String message) {
    super(message);
  }

  public AiUnavailableException(String message, Throwable cause) {
    super(message, cause);
  }
}
