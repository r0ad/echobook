package io.r0ad.echobook.domain.conversation;

import java.time.Instant;
import java.util.Objects;

/** 一条会话线：属于一本书，可指定讲述者，记录最后一条消息、状态与续接摘要。 */
public record Conversation(
    String id,
    String bookId,
    String storytellerId,
    ConversationState state,
    String lastTurnId,
    Instant createdAt,
    Instant updatedAt,
    String summary) {

  public Conversation(
      String id,
      String bookId,
      String storytellerId,
      ConversationState state,
      String lastTurnId,
      Instant createdAt,
      Instant updatedAt) {
    this(id, bookId, storytellerId, state, lastTurnId, createdAt, updatedAt, null);
  }

  public Conversation {
    id = requireText(id, "id");
    bookId = requireText(bookId, "bookId");
    Objects.requireNonNull(state, "state");
    Objects.requireNonNull(createdAt, "createdAt");
    Objects.requireNonNull(updatedAt, "updatedAt");
    storytellerId = normalize(storytellerId);
    lastTurnId = normalize(lastTurnId);
    summary = normalize(summary);
  }

  public static Conversation create(String id, String bookId, String storytellerId, Instant now) {
    return new Conversation(id, bookId, storytellerId, ConversationState.IDLE, null, now, now, null);
  }

  public Conversation withState(ConversationState newState, Instant now) {
    return new Conversation(id, bookId, storytellerId, newState, lastTurnId, createdAt, now, summary);
  }

  public Conversation withLastTurn(String turnId, Instant now) {
    return new Conversation(id, bookId, storytellerId, state, turnId, createdAt, now, summary);
  }

  public Conversation withSummary(String newSummary, Instant now) {
    return new Conversation(id, bookId, storytellerId, state, lastTurnId, createdAt, now, newSummary);
  }

  private static String requireText(String value, String field) {
    if (value == null || value.isBlank()) {
      throw new IllegalArgumentException(field + " 不能为空");
    }
    return value.strip();
  }

  private static String normalize(String value) {
    if (value == null) {
      return null;
    }
    String stripped = value.strip();
    return stripped.isEmpty() ? null : stripped;
  }
}
