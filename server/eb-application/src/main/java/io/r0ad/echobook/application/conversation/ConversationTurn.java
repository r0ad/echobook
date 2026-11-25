package io.r0ad.echobook.application.conversation;

import io.r0ad.echobook.domain.conversation.Conversation;
import io.r0ad.echobook.domain.conversation.Message;

/** 一次追问的完整回合：更新后的会话、讲述者的消息、系统的回应。 */
public record ConversationTurn(Conversation conversation, Message userMessage, Message reply) {}
