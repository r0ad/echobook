package io.r0ad.echobook.domain.memory;

/** 抽取器返回的候选；尚未落库，quote 必须来自讲述原文。 */
public record CandidateMemory(MemoryType type, String value, String normalizedValue, String quote) {

  public CandidateMemory(MemoryType type, String value, String quote) {
    this(type, requireText(value), Memory.normalizeValue(value), requireText(quote));
  }

  public CandidateMemory {
    if (type == null) {
      throw new IllegalArgumentException("type 不能为空");
    }
    value = requireText(value);
    normalizedValue = requireText(normalizedValue);
    quote = requireText(quote);
    if (value.length() > Memory.MAX_VALUE_LENGTH) {
      throw new IllegalArgumentException("记忆内容最多 " + Memory.MAX_VALUE_LENGTH + " 个字符");
    }
    if (quote.length() > Memory.MAX_QUOTE_LENGTH) {
      throw new IllegalArgumentException("记忆出处最多 " + Memory.MAX_QUOTE_LENGTH + " 个字符");
    }
  }

  private static String requireText(String value) {
    if (value == null || value.isBlank()) {
      throw new IllegalArgumentException("记忆字段不能为空");
    }
    return value.strip();
  }
}
