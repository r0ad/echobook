package io.r0ad.echobook.domain.outline;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.Instant;
import java.util.List;
import org.junit.jupiter.api.Test;

class OutlineTest {

  private static final Instant NOW = Instant.parse("2026-11-25T03:00:00Z");

  @Test
  void themesAreInFixedOrder() {
    assertThat(OutlineTheme.ordered())
        .extracting(OutlineTheme::label)
        .containsExactly(
            "故土", "童年", "父母", "求学", "青春", "成家",
            "为人父母", "职业", "时代", "故人", "手艺", "家训");
    assertThat(OutlineTheme.UNSORTED.isOrdered()).isFalse();
  }

  @Test
  void outlineDerivesChaptersAndGaps() {
    var childhood = OutlineNode.chapter("b1", 1, OutlineTheme.CHILDHOOD, 1, NOW);
    var career = OutlineNode.chapter("b1", 1, OutlineTheme.CAREER, 2, NOW);
    var s1 = OutlineNode.story("b1", 1, childhood.id(), "s1", 1, NOW);
    var s2 = OutlineNode.story("b1", 1, childhood.id(), "s2", 2, NOW);
    var s3 = OutlineNode.story("b1", 1, career.id(), "s3", 1, NOW);

    var outline = new Outline("b1", 1, List.of(s1, career, s2, childhood, s3), NOW);

    assertThat(outline.chapters()).extracting(OutlineNode::theme)
        .containsExactly(OutlineTheme.CHILDHOOD, OutlineTheme.CAREER);
    assertThat(outline.storiesOf(childhood.id())).extracting(OutlineNode::storyId)
        .containsExactly("s1", "s2");
    assertThat(outline.coveredThemes())
        .containsExactlyInAnyOrder(OutlineTheme.CHILDHOOD, OutlineTheme.CAREER);
    assertThat(outline.gaps()).hasSize(10).doesNotContain(OutlineTheme.CHILDHOOD, OutlineTheme.CAREER);
    assertThat(outline.storyIds()).containsExactlyInAnyOrder("s1", "s2", "s3");
  }

  @Test
  void chapterRejectsStoryAndParent() {
    assertThatThrownBy(() ->
        new OutlineNode("n1", "b1", 1, OutlineNodeType.CHAPTER, OutlineTheme.CHILDHOOD,
            "p1", "s1", 1, "童年", NOW))
        .isInstanceOf(IllegalArgumentException.class);
  }

  @Test
  void storyRequiresParentAndStoryId() {
    assertThatThrownBy(() ->
        new OutlineNode("n1", "b1", 1, OutlineNodeType.STORY, null, "c1", null, 1, null, NOW))
        .isInstanceOf(IllegalArgumentException.class);
  }
}
