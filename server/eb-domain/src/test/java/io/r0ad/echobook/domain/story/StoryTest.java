package io.r0ad.echobook.domain.story;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.Instant;
import org.junit.jupiter.api.Test;

class StoryTest {

  private static final Instant NOW = Instant.parse("2026-11-25T02:00:00Z");

  @Test
  void acceptsTwentyCharsAndKeepsWordCount() {
    String content = "一二三四五六七八九十一二三四五六七八九十";

    Story story = new Story("s1", "b1", "u1", content, StoryStatus.DONE, 20, NOW, NOW);

    assertThat(story.wordCount()).isEqualTo(20);
    assertThat(story.content()).isEqualTo(content);
  }

  @Test
  void rejectsContentShorterThanTwentyChars() {
    assertThatThrownBy(
            () -> new Story("s1", "b1", "u1", "太短了", StoryStatus.DRAFT, 3, NOW, NOW))
        .isInstanceOf(IllegalArgumentException.class)
        .hasMessageContaining("20");
  }

  @Test
  void rejectsWordCountMismatch() {
    String content = "一二三四五六七八九十一二三四五六七八九十";

    assertThatThrownBy(
            () -> new Story("s1", "b1", "u1", content, StoryStatus.DRAFT, 19, NOW, NOW))
        .isInstanceOf(IllegalArgumentException.class)
        .hasMessageContaining("wordCount");
  }
}
