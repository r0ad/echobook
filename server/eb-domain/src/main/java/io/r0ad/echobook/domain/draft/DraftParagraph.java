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
    normalized = normalizeForConfirmation(normalized, needsConfirmation);
    return new DraftParagraph(id, draftId, orderNo, normalized, sourceQuote, needsConfirmation, createdAt);
  }

  /**
   * 返回用于落盘的正文。无需核对时原样返回；需要核对时先去掉尾部所有空白与重复的
   * {@value #CONFIRMATION_MARK}，再追加恰好一个标记，并在规范化后检查 2000 字上限。
   */
  public static String normalizeForConfirmation(String text, boolean needsConfirmation) {
    if (!needsConfirmation) {
      return text;
    }
    String normalized = text == null ? "" : text.strip();
    while (normalized.endsWith(CONFIRMATION_MARK)) {
      normalized =
          normalized
              .substring(0, normalized.length() - CONFIRMATION_MARK.length())
              .stripTrailing();
    }
    String marked = normalized + CONFIRMATION_MARK;
    if (marked.length() > MAX_TEXT_LENGTH) {
      throw new IllegalArgumentException("段落最多 " + MAX_TEXT_LENGTH + " 个字");
    }
    return marked;
  }
}
