package io.r0ad.echobook.domain.draft;

/** 段落层核对状态：所有抽取事实都处置完成后才是 VERIFIED。 */
public enum VerificationStatus {
  UNVERIFIED,
  VERIFIED
}
