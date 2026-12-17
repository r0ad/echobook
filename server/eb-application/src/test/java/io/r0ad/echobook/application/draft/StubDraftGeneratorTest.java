package io.r0ad.echobook.application.draft;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import io.r0ad.echobook.domain.draft.GenerateDraftInput;
import io.r0ad.echobook.domain.draft.GeneratedDraft;
import org.junit.jupiter.api.Test;

class StubDraftGeneratorTest {

  private final StubDraftGenerator generator = new StubDraftGenerator();

  @Test
  void splitsSentencesIntoAtMostFiveParagraphsWithExactQuotes() {
    String content =
        "小时候最难忘的事，是跟着父亲去城南电影院。那天下着小雨，我们提前到了。"
            + "父亲买了两个肉包子，说看完再吃。散场时雨停了，他背着我走回家。"
            + "母亲在家做饭，问我们电影好不好看。";

    GeneratedDraft draft = generator.generate(new GenerateDraftInput("我的一生", content));

    assertThat(draft.paragraphs()).hasSize(5);
    assertThat(draft.title()).isEqualTo("小时候最难忘的事，是跟着父亲");
    for (var paragraph : draft.paragraphs()) {
      assertThat(content).contains(paragraph.sourceQuote());
      assertThat(paragraph.needsConfirmation()).isFalse();
    }
  }

  @Test
  void titleIsTruncatedAndParagraphTextKeepsFirstPerson() {
    String content = "我十七岁那年离开村子去城里打工，第一份工作是在建筑工地搬砖。后来学了木工。";

    GeneratedDraft draft = generator.generate(new GenerateDraftInput("我的一生", content));

    assertThat(draft.title().length()).isLessThanOrEqualTo(14);
    assertThat(draft.paragraphs().get(0).text()).startsWith("我十七岁那年");
    assertThat(draft.paragraphs().get(0).text()).endsWith("。");
  }

  @Test
  void textWithoutPunctuationStillProducesOneParagraph() {
    String content = "我一直记得那个院子";

    GeneratedDraft draft = generator.generate(new GenerateDraftInput("我的一生", content));

    assertThat(draft.paragraphs()).hasSize(1);
    assertThat(draft.paragraphs().get(0).sourceQuote()).isEqualTo(content);
  }

  @Test
  void rejectsContentWithoutUsableSentence() {
    assertThatThrownBy(
            () -> generator.generate(new GenerateDraftInput("我的一生", "。！？")))
        .isInstanceOf(IllegalStateException.class);
  }

  @Test
  void keepsShortSentencesAndSkipsGreetingAsTitle() {
    String content = "你好。嗯。我记得那一年。";

    GeneratedDraft draft = generator.generate(new GenerateDraftInput("我的一生", content));

    assertThat(draft.title()).isEqualTo("我记得那一年");
    String allText = draft.paragraphs().stream()
        .map(paragraph -> paragraph.text())
        .reduce("", (left, right) -> left + right);
    assertThat(allText).contains("你好").contains("嗯").contains("我记得那一年");
    assertThat(draft.paragraphs().stream().map(p -> p.sourceQuote()).reduce("", String::concat))
        .contains("你好").contains("嗯").contains("我记得那一年");
  }
}
