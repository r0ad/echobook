package io.r0ad.echobook.domain.outline;

import java.util.Arrays;
import java.util.List;

/** 12 个固定主题；顺序即章节顺序。UNSORTED 只用于展示，不生成章节。 */
public enum OutlineTheme {
  HOMELAND("故土", 1),
  CHILDHOOD("童年", 2),
  PARENTS("父母", 3),
  SCHOOLING("求学", 4),
  YOUTH("青春", 5),
  MARRIAGE("成家", 6),
  PARENTHOOD("为人父母", 7),
  CAREER("职业", 8),
  ERA("时代", 9),
  LOVED_ONES("故人", 10),
  CRAFT("手艺", 11),
  FAMILY_VALUES("家训", 12),
  UNSORTED("未归类", 99);

  private final String label;
  private final int sortOrder;

  OutlineTheme(String label, int sortOrder) {
    this.label = label;
    this.sortOrder = sortOrder;
  }

  public String label() {
    return label;
  }

  public int sortOrder() {
    return sortOrder;
  }

  public boolean isOrdered() {
    return this != UNSORTED;
  }

  public static List<OutlineTheme> ordered() {
    return Arrays.stream(values()).filter(OutlineTheme::isOrdered).toList();
  }
}
