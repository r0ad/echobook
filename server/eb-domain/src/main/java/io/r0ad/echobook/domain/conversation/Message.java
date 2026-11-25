package io.r0ad.echobook.domain.conversation;

import java.time.Instant;
import java.util.Objects;

/** 只追加的一条消息；同一 turnId 下至多一条 user 与一条 assistant。 */
public record Message(
    String id,
    String conversationId,
    String turnId,
    MessageRole role,
    String content,
    Instant createdAt) {

  public static final int MAX_CONTENT_LENGTH = 2000;

  public Message {
    id = requireText(id, "id");
    conversationId = requireText(conversationId, "conversationId");
    turnId = requireText(turnId, "turnId");
    Objects.requireNonNull(role, "role");
    Objects.requireNonNull(createdAt, "createdAt");
    content = content == null ? "" : content.strip();
    if (content.isEmpty()) {
      throw new IllegalArgumentException("消息内容不能为空");
    }
    if (content.length() > MAX_CONTENT_LENGTH) {
      throw new IllegalArgumentException("消息最多 " + MAX_CONTENT_LENGTH + " 个字符");
    }
  }

  public static Message user(String id, String conversationId, String turnId, String content, Instant now) {
    return new Message(id, conversationId, turnId, MessageRole.USER, content, now);
  }

  public static Message assistant(String id, String conversationId, String turnId, String content, Instant now) {
    return new Message(id, conversationId, turnId, MessageRole.ASSISTANT, content, now);
  }

  public static Message system(String id, String conversationId, String turnId, String content, Instant now) {
    return new Message(id, conversationId, turnId, MessageRole.SYSTEM, content, now);
  }

  private static String requireText(String value, String field) {
    if (value == null || value.isBlank()) {
      throw new IllegalArgumentException(field + " 不能为空");
    }
    return value.strip();
  }
}
