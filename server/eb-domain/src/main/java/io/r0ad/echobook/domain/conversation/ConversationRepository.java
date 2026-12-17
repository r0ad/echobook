package io.r0ad.echobook.domain.conversation;

import java.util.List;
import java.util.Optional;

/** 会话与消息的持久化端口；实现负责按 conversationId 强隔离。 */
public interface ConversationRepository {

  void save(Conversation conversation);

  Optional<Conversation> findById(String id);

  void append(Message message);

  List<Message> listMessages(String conversationId, int limit);

  /** 按时间顺序返回全部用户原话，用于用户确认后把会话快照收进书中。 */
  List<Message> listUserMessages(String conversationId);

  int countAssistantMessages(String conversationId);

  Optional<Message> findLastAssistantMessage(String conversationId);

  /** 同一本书里最近一次留下摘要的其他会话，用于新会话续接。 */
  Optional<Conversation> findLatestSummary(String bookId, String excludeConversationId);
}
