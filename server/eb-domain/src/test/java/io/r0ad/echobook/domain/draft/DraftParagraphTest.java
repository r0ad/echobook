package io.r0ad.echobook.domain.draft;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.Instant;
import org.junit.jupiter.api.Test;

class DraftParagraphTest {

  private static final Instant NOW = Instant.parse("2026-12-15T03:00:00Z");
  private static final String MARK = DraftParagraph.CONFIRMATION_MARK;

  @Test
  void needsConfirmationAddsExactlyOneMark() {
    assertThat(DraftParagraph.normalizeForConfirmation("新的段落", true))
        .isEqualTo("新的段落" + MARK);
    assertThat(DraftParagraph.normalizeForConfirmation("已有" + MARK, true))
        .isEqualTo("已有" + MARK);
    assertThat(DraftParagraph.normalizeForConfirmation("已有" + MARK + MARK, true))
        .isEqualTo("已有" + MARK);
  }

  @Test
  void repeatedMarksWithWhitespaceCollapseToOne() {
    String marked = "  改过的段落 " + MARK + "  " + MARK + "\n " + MARK + " \t";
    assertThat(DraftParagraph.normalizeForConfirmation(marked, true))
        .isEqualTo("改过的段落" + MARK);

    assertThat(DraftParagraph.normalizeForConfirmation("段落 " + MARK + "   ", true))
        .isEqualTo("段落" + MARK);
    assertThat(DraftParagraph.normalizeForConfirmation(MARK + " " + MARK, true))
        .isEqualTo(MARK);
  }

  @Test
  void noConfirmationReturnsTextExactlyAsGiven() {
    String original = "  原样 " + MARK + "  " + MARK + "  ";
    assertThat(DraftParagraph.normalizeForConfirmation(original, false)).isEqualTo(original);
    assertThat(DraftParagraph.normalizeForConfirmation("原样", false)).isEqualTo("原样");
    assertThat(DraftParagraph.normalizeForConfirmation(null, false)).isNull();
  }

  @Test
  void lengthBoundaryIsCheckedAfterNormalization() {
    String exact = "字".repeat(DraftParagraph.MAX_TEXT_LENGTH - MARK.length());
    String normalized = DraftParagraph.normalizeForConfirmation(exact, true);
    assertThat(normalized).hasSize(DraftParagraph.MAX_TEXT_LENGTH);
    assertThat(normalized).endsWith(MARK);
    assertThat(normalized.indexOf(MARK)).isEqualTo(exact.length());

    String oneTooLong = "字".repeat(DraftParagraph.MAX_TEXT_LENGTH - MARK.length() + 1);
    assertThatThrownBy(() -> DraftParagraph.normalizeForConfirmation(oneTooLong, true))
        .isInstanceOf(IllegalArgumentException.class)
        .hasMessageContaining(String.valueOf(DraftParagraph.MAX_TEXT_LENGTH));
  }

  @Test
  void existingMarkDoesNotBuyMoreRoomPastTheLimit() {
    String atLimit = "字".repeat(DraftParagraph.MAX_TEXT_LENGTH - MARK.length()) + MARK;
    assertThat(DraftParagraph.normalizeForConfirmation(atLimit, true)).isEqualTo(atLimit);

    String overLimitWithMark =
        "字".repeat(DraftParagraph.MAX_TEXT_LENGTH - MARK.length() + 1) + MARK;
    assertThatThrownBy(() -> DraftParagraph.normalizeForConfirmation(overLimitWithMark, true))
        .isInstanceOf(IllegalArgumentException.class);
  }

  @Test
  void ofUsesNormalizationAndKeepsExistingOutput() {
    DraftParagraph marked =
        DraftParagraph.of("p1", "d1", 1, " 新增段落 ", "原话", true, NOW);
    assertThat(marked.text()).isEqualTo("新增段落" + MARK);
    assertThat(marked.needsConfirmation()).isTrue();

    DraftParagraph repeated =
        DraftParagraph.of("p2", "d1", 2, "改写" + MARK + "  " + MARK, "原话", true, NOW);
    assertThat(repeated.text()).isEqualTo("改写" + MARK);

    DraftParagraph clean =
        DraftParagraph.of("p3", "d1", 3, "  原样段落  ", "原话", false, NOW);
    assertThat(clean.text()).isEqualTo("原样段落");
    assertThat(clean.needsConfirmation()).isFalse();
  }

  @Test
  void ofRejectsNormalizedOverflowWithoutTruncating() {
    String tooLong = "字".repeat(DraftParagraph.MAX_TEXT_LENGTH - MARK.length() + 1);
    assertThatThrownBy(
            () -> DraftParagraph.of("p1", "d1", 1, tooLong, "原话", true, NOW))
        .isInstanceOf(IllegalArgumentException.class);
  }
}
