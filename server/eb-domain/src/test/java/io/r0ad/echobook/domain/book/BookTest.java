package io.r0ad.echobook.domain.book;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.Instant;
import org.junit.jupiter.api.Test;

class BookTest {

  private static final Instant NOW = Instant.parse("2026-11-25T02:00:00Z");

  @Test
  void trimsTitleAndNormalizesBlankOptionalFields() {
    Book book = new Book("b1", "  给妈妈的书  ", "   ", "", "u1", BookStatus.DRAFTING, NOW, NOW);

    assertThat(book.title()).isEqualTo("给妈妈的书");
    assertThat(book.subtitle()).isNull();
    assertThat(book.dedication()).isNull();
  }

  @Test
  void rejectsBlankTitle() {
    assertThatThrownBy(
            () -> new Book("b1", "   ", null, null, "u1", BookStatus.DRAFTING, NOW, NOW))
        .isInstanceOf(IllegalArgumentException.class)
        .hasMessageContaining("标题");
  }

  @Test
  void rejectsTooLongTitle() {
    String title = "长".repeat(Book.MAX_TITLE_LENGTH + 1);

    assertThatThrownBy(
            () -> new Book("b1", title, null, null, "u1", BookStatus.DRAFTING, NOW, NOW))
        .isInstanceOf(IllegalArgumentException.class);
  }
}
