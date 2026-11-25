package io.r0ad.echobook.domain.draft;

import java.time.Instant;
import java.util.Objects;

/**
 * 成稿的一段。sourceQuote 必须逐字来自讲述原文，供"点句回原文"。
 */
public record DraftParagraph(
    String id,
    String draftId,
    int orderNo,
    String text,
    String sourceQuote,
    boolean needsConfirmation,
    Instant createdAt) {

  public static final int MAX_TEXT_LENGTH = 2000;
  public static final int MAX_QUOTE_LENGTH = 1000;
  public static final String CONFIRMATION_MARK = "[待确认]";

  public DraftParagraph {
    Objects.requireNonNull(id, "id");
    Objects.requireNonNull(draftId, "draftId");
    Objects.requireNonNull(createdAt, "createdAt");
    text = text == null ? "" : text.strip();
    sourceQuote = sourceQuote == null ? "" : sourceQuote.strip();
    if (text.isEmpty()) {
      throw new IllegalArgumentException("段落正文不能为空");
    }
    if (text.length() > MAX_TEXT_LENGTH) {
      throw new IllegalArgumentException("段落最多 " + MAX_TEXT_LENGTH + " 个字");
    }
    if (sourceQuote.isEmpty()) {
      throw new IllegalArgumentException("段落必须带原文出处");
    }
    if (sourceQuote.length() > MAX_QUOTE_LENGTH) {
      throw new IllegalArgumentException("出处最多 " + MAX_QUOTE_LENGTH + " 个字");
    }
    if (orderNo < 1) {
      throw new IllegalArgumentException("段落序号从 1 开始");
    }
    if (needsConfirmation && !text.endsWith(CONFIRMATION_MARK)) {
      throw new IllegalArgumentException("待确认段落必须以 " + CONFIRMATION_MARK + " 结尾");
    }
  }

  /** 方便生成器/服务构造：待确认时自动补标记。 */
  public static DraftParagraph of(
      String id,
      String draftId,
      int orderNo,
      String text,
      String sourceQuote,
      boolean needsConfirmation,
      Instant createdAt) {
    String normalized = text == null ? "" : text.strip();
    if (needsConfirmation && !normalized.endsWith(CONFIRMATION_MARK)) {
      normalized = normalized + CONFIRMATION_MARK;
    }
    return new DraftParagraph(id, draftId, orderNo, normalized, sourceQuote, needsConfirmation, createdAt);
  }
}
