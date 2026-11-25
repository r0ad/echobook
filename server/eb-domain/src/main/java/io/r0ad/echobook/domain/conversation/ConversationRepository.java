package io.r0ad.echobook.domain.conversation;

import java.util.List;
import java.util.Optional;

/** 会话与消息的持久化端口；实现负责按 conversationId 强隔离。 */
public interface ConversationRepository {

  void save(Conversation conversation);

  Optional<Conversation> findById(String id);

  void append(Message message);

  List<Message> listMessages(String conversationId, int limit);

  int countAssistantMessages(String conversationId);

  Optional<Message> findLastAssistantMessage(String conversationId);
}
