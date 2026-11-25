package io.r0ad.echobook.domain.memory;

/** 记忆状态：候选先待确认，确认后才可当事实使用。 */
public enum MemoryStatus {
  PENDING,
  CONFIRMED,
  DISMISSED
}
