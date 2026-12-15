package io.r0ad.echobook.application.render;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import org.junit.jupiter.api.Test;

class PreviewStoryTest {

  @Test
  void keepsParagraphsInOrderAndDefensivelyCopiesTheList() {
    List<String> source = new ArrayList<>(List.of("第一段", "第二段"));

    PreviewStory story = new PreviewStory("标题", source, 0);
    source.add("后来加的");

    assertThat(story.title()).isEqualTo("标题");
    assertThat(story.paragraphs()).containsExactly("第一段", "第二段");
    assertThat(story.photoCount()).isZero();
    assertThatThrownBy(() -> story.paragraphs().add("x"))
        .isInstanceOf(UnsupportedOperationException.class);
  }

  @Test
  void rejectsMissingOrEmptyFields() {
    assertThatThrownBy(() -> new PreviewStory(null, List.of("正文"), 0))
        .isInstanceOf(IllegalArgumentException.class);
    assertThatThrownBy(() -> new PreviewStory("  ", List.of("正文"), 0))
        .isInstanceOf(IllegalArgumentException.class);
    assertThatThrownBy(() -> new PreviewStory("标题", null, 0))
        .isInstanceOf(IllegalArgumentException.class);
    assertThatThrownBy(() -> new PreviewStory("标题", List.of(), 0))
        .isInstanceOf(IllegalArgumentException.class);
    assertThatThrownBy(() -> new PreviewStory("标题", Arrays.asList("第一段", null), 0))
        .isInstanceOf(IllegalArgumentException.class);
    assertThatThrownBy(() -> new PreviewStory("标题", List.of("第一段", "  "), 0))
        .isInstanceOf(IllegalArgumentException.class);
    assertThatThrownBy(() -> new PreviewStory("标题", List.of("正文"), -1))
        .isInstanceOf(IllegalArgumentException.class);
  }
}
