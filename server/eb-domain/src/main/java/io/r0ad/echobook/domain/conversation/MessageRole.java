package io.r0ad.echobook.domain.conversation;

/** 消息角色。system 用于收尾/提示，不计入追问数。 */
public enum MessageRole {
  USER,
  ASSISTANT,
  SYSTEM
}
