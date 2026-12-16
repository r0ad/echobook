package io.r0ad.echobook.domain.book;

import java.time.Instant;
import java.util.Objects;

/** 一本躺在回收站里的书：正文数据保持原样，只记录何时被所有者移入。 */
public record TrashedBook(Book book, Instant trashedAt) {

  public TrashedBook {
    Objects.requireNonNull(book, "book");
    Objects.requireNonNull(trashedAt, "trashedAt");
  }
}
