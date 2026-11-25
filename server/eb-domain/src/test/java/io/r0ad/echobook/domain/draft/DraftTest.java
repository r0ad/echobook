package io.r0ad.echobook.domain.draft;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.Instant;
import org.junit.jupiter.api.Test;

class DraftTest {

  private static final Instant NOW = Instant.parse("2026-11-25T03:00:00Z");

  @Test
  void draftRequiresTitleAndPositiveVersion() {
    assertThatThrownBy(
            () -> new Draft("d1", "b1", "s1", 1, " ", DraftStatus.DRAFT, "user-1", NOW))
        .isInstanceOf(IllegalArgumentException.class);
    assertThatThrownBy(
            () -> new Draft("d1", "b1", "s1", 0, "标题", DraftStatus.DRAFT, "user-1", NOW))
        .isInstanceOf(IllegalArgumentException.class);
  }

  @Test
  void paragraphRequiresSourceQuoteAndConfirmationMark() {
    assertThatThrownBy(
            () -> new DraftParagraph("p1", "d1", 1, "正文", " ", false, NOW))
        .isInstanceOf(IllegalArgumentException.class);
    assertThatThrownBy(
            () -> new DraftParagraph("p1", "d1", 1, "正文", "原话", true, NOW))
        .isInstanceOf(IllegalArgumentException.class);
  }

  @Test
  void ofAddsConfirmationMarkAutomatically() {
    DraftParagraph p =
        DraftParagraph.of("p1", "d1", 1, "他可能去过城南", "原话", true, NOW);

    assertThat(p.text()).isEqualTo("他可能去过城南[待确认]");
    assertThat(p.needsConfirmation()).isTrue();
  }

  @Test
  void generatedDraftRejectsEmpty() {
    assertThatThrownBy(() -> new GeneratedDraft("标题", java.util.List.of()))
        .isInstanceOf(IllegalArgumentException.class);
    assertThatThrownBy(() -> new GeneratedParagraph("", "原话", false))
        .isInstanceOf(IllegalArgumentException.class);
  }
}
