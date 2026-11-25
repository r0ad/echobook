package io.r0ad.echobook.application.conversation;

import io.r0ad.echobook.domain.conversation.Conversation;
import io.r0ad.echobook.domain.conversation.Message;
import java.util.List;

/** 会话详情：会话本体 + 最近消息。 */
public record ConversationDetail(Conversation conversation, List<Message> messages) {

  public ConversationDetail {
    messages = messages == null ? List.of() : List.copyOf(messages);
  }
}
