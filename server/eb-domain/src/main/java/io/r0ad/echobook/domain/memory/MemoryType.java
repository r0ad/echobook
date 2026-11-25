package io.r0ad.echobook.domain.memory;

/** 记忆的类型；P1 只会抽 PERSON 与 PLACE，其余枚举为后续切片保留。 */
public enum MemoryType {
  PERSON,
  PLACE,
  EVENT,
  QUESTION
}
