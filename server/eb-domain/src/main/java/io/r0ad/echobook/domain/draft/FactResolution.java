package io.r0ad.echobook.domain.draft;

/** 作者对一条事实的处置状态；只有 CONFIRMED 不再阻止最终稿确认与预览。 */
public enum FactResolution {
  PENDING,
  CONFIRMED
}
