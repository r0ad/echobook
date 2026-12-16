package io.r0ad.echobook.domain.draft;

import java.time.Instant;
import java.util.Objects;

/** 一条已落库的段落事实。旧版本事实只读；处置动作通过保存新版本追加记录。 */
public record DraftFact(
    String id,
    String draftId,
    String paragraphId,
    int orderNo,
    FactType type,
    String value,
    FactStatus status,
    String evidence,
    FactResolution resolution,
    String resolvedBy,
    Instant resolvedAt) {

  public static final int MAX_VALUE_LENGTH = 256;
  public static final int MAX_EVIDENCE_LENGTH = 512;

  public DraftFact {
    Objects.requireNonNull(id, "id");
    Objects.requireNonNull(draftId, "draftId");
    Objects.requireNonNull(paragraphId, "paragraphId");
    Objects.requireNonNull(type, "type");
    Objects.requireNonNull(status, "status");
    value = value == null ? "" : value.strip();
    evidence = evidence == null ? "" : evidence.strip();
    if (orderNo < 1) {
      throw new IllegalArgumentException("事实序号从 1 开始");
    }
    if (value.isEmpty()) {
      throw new IllegalArgumentException("事实内容不能为空");
    }
    if (value.length() > MAX_VALUE_LENGTH) {
      throw new IllegalArgumentException("事实内容最多 " + MAX_VALUE_LENGTH + " 个字");
    }
    if (evidence.length() > MAX_EVIDENCE_LENGTH) {
      throw new IllegalArgumentException("依据最多 " + MAX_EVIDENCE_LENGTH + " 个字");
    }
    resolution = resolution == null ? FactResolution.PENDING : resolution;
  }

  /** 复制为另一版本的段落事实，保留旧的上一处置结果；旧版本记录本身永不改写。 */
  public DraftFact copyTo(String newId, String newDraftId, String newParagraphId, int newOrderNo) {
    return new DraftFact(
        newId,
        newDraftId,
        newParagraphId,
        newOrderNo,
        type,
        value,
        status,
        evidence,
        resolution,
        resolvedBy,
        resolvedAt);
  }

  public DraftFact confirmedBy(String newId, String newDraftId, String newParagraphId, int newOrderNo,
      String userId, Instant at) {
    return new DraftFact(
        newId,
        newDraftId,
        newParagraphId,
        newOrderNo,
        type,
        value,
        status,
        evidence,
        FactResolution.CONFIRMED,
        userId,
        at);
  }
}
