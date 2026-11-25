package io.r0ad.echobook.domain.conversation;

/** 会话状态；与 docs/04 §2.5 的状态集合保持一致，P1 只用到其中四个。 */
public enum ConversationState {
  IDLE,
  ASKING,
  THINKING,
  REPLYING,
  PAUSED,
  FINISHED
}
