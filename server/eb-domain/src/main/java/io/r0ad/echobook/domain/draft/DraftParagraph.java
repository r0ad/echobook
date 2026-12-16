package io.r0ad.echobook.domain.draft;

import java.time.Instant;
import java.util.List;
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
    Instant createdAt,
    VerificationStatus verificationStatus,
    List<DraftFact> facts) {

  public static final int MAX_TEXT_LENGTH = 2000;
  public static final int MAX_QUOTE_LENGTH = 1000;
  public static final String CONFIRMATION_MARK = "[待确认]";

  public DraftParagraph {
    Objects.requireNonNull(id, "id");
    Objects.requireNonNull(draftId, "draftId");
    Objects.requireNonNull(createdAt, "createdAt");
    facts = facts == null ? List.of() : List.copyOf(facts);
    verificationStatus = verificationStatus == null ? VerificationStatus.UNVERIFIED : verificationStatus;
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
    for (DraftFact fact : facts) {
      if (!id.equals(fact.paragraphId()) || !draftId.equals(fact.draftId())) {
        throw new IllegalArgumentException("事实必须归属当前段落与成稿");
      }
    }
  }

  /** 兼容旧调用：未显式核对过的段落默认 UNVERIFIED（无需确认的旧测试构造除外由 of 决定）。 */
  public DraftParagraph(
      String id,
      String draftId,
      int orderNo,
      String text,
      String sourceQuote,
      boolean needsConfirmation,
      Instant createdAt) {
    this(
        id,
        draftId,
        orderNo,
        text,
        sourceQuote,
        needsConfirmation,
        createdAt,
        needsConfirmation ? VerificationStatus.UNVERIFIED : VerificationStatus.VERIFIED,
        List.of());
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
    return of(
        id,
        draftId,
        orderNo,
        text,
        sourceQuote,
        needsConfirmation,
        createdAt,
        needsConfirmation ? VerificationStatus.UNVERIFIED : VerificationStatus.VERIFIED,
        List.of());
  }

  /** 带事实校验结果的规范化构造入口。 */
  public static DraftParagraph of(
      String id,
      String draftId,
      int orderNo,
      String text,
      String sourceQuote,
      boolean needsConfirmation,
      Instant createdAt,
      VerificationStatus verificationStatus,
      List<DraftFact> facts) {
    String normalized = text == null ? "" : text.strip();
    normalized = normalizeForConfirmation(normalized, needsConfirmation);
    return new DraftParagraph(
        id,
        draftId,
        orderNo,
        normalized,
        sourceQuote,
        needsConfirmation,
        createdAt,
        verificationStatus,
        facts);
  }

  public long pendingFacts() {
    return facts.stream().filter(fact -> fact.resolution() == FactResolution.PENDING).count();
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
