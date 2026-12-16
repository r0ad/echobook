package io.r0ad.echobook.domain.draft;

/** 可核对声明的类别；STATEMENT 用于无可抽取实体但整段找不到原文依据的兜底。 */
public enum FactType {
  YEAR,
  DATE,
  NUMBER,
  PERSON,
  PLACE,
  ORGANIZATION,
  STATEMENT
}
