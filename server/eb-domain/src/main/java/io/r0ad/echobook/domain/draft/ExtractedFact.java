package io.r0ad.echobook.domain.draft;

import java.util.Objects;

/** 尚未落库的事实抽取结果，由 {@link FactChecker} 确定性产出。 */
public record ExtractedFact(FactType type, String value, FactStatus status, String evidence) {

  public ExtractedFact {
    Objects.requireNonNull(type, "type");
    Objects.requireNonNull(status, "status");
    value = value == null ? "" : value.strip();
    evidence = evidence == null ? "" : evidence.strip();
    if (value.isEmpty()) {
      throw new IllegalArgumentException("事实内容不能为空");
    }
  }
}
