package io.r0ad.echobook.infrastructure.ai;

import static org.assertj.core.api.Assertions.assertThat;

import io.r0ad.echobook.domain.draft.GenerateDraftInput;
import io.r0ad.echobook.domain.draft.GeneratedDraft;
import java.time.Duration;
import org.junit.jupiter.api.Test;

class LlmDraftGeneratorTest {

  private static final String STORY =
      "小时候，我跟着父亲去城南电影院看电影，那天下着小雨。母亲在家做饭，等我们回来。";

  private final AiProperties properties = properties();

  @Test
  void parsesValidJsonWhenQuotesCoverTheWholeStory() {
    String json =
        """
        {"title":"城南电影院","paragraphs":[
          {"text":"小时候，我跟着父亲去城南电影院看电影，那天下着小雨。","sourceQuote":"小时候，我跟着父亲去城南电影院看电影，那天下着小雨。","needsConfirmation":false},
          {"text":"母亲在家做饭，等我们回来。","sourceQuote":"母亲在家做饭，等我们回来。","needsConfirmation":false}
        ]}
        """;
    LlmDraftGenerator generator = generator(json);

    GeneratedDraft draft = generator.generate(new GenerateDraftInput("我的一生", STORY));

    assertThat(draft.title()).isEqualTo("城南电影院");
    assertThat(draft.paragraphs()).hasSize(2);
    assertThat(draft.paragraphs().get(0).sourceQuote())
        .isEqualTo("小时候，我跟着父亲去城南电影院看电影，那天下着小雨。");
    assertThat(draft.paragraphs()).extracting(p -> p.text())
        .containsExactly("小时候，我跟着父亲去城南电影院看电影，那天下着小雨。", "母亲在家做饭，等我们回来。");
  }

  @Test
  void stripsMarkdownFence() {
    String json =
        """
        ```json
        {"title":"一场雨","paragraphs":[{"text":"一段改写","sourceQuote":"小时候，我跟着父亲去城南电影院看电影，那天下着小雨。母亲在家做饭，等我们回来。","needsConfirmation":false}]}
        ```
        """;
    GeneratedDraft draft = generator(json).generate(new GenerateDraftInput("我的一生", STORY));

    assertThat(draft.title()).isEqualTo("一场雨");
    assertThat(draft.paragraphs()).hasSize(1);
  }

  @Test
  void usesOriginalQuoteInsteadOfModelRewriteWhenCoverageIsComplete() {
    String json =
        """
        {"title":"城南电影院","paragraphs":[
          {"text":"讲述者说，他父亲带他去北京看了电影。","sourceQuote":"小时候，我跟着父亲去城南电影院看电影，那天下着小雨。","needsConfirmation":false},
          {"text":"妈妈做饭。","sourceQuote":"母亲在家做饭，等我们回来。","needsConfirmation":false}
        ]}
        """;

    GeneratedDraft draft = generator(json).generate(new GenerateDraftInput("我的一生", STORY));

    assertThat(draft.paragraphs()).extracting(p -> p.text())
        .containsExactly("小时候，我跟着父亲去城南电影院看电影，那天下着小雨。", "母亲在家做饭，等我们回来。");
  }

  @Test
  void fallsBackWhenModelOmitsBeginningOfStory() {
    String json =
        """
        {"title":"只有后半段","paragraphs":[
          {"text":"那天下着小雨。","sourceQuote":"那天下着小雨。","needsConfirmation":false},
          {"text":"母亲在家做饭，等我们回来。","sourceQuote":"母亲在家做饭，等我们回来。","needsConfirmation":false}
        ]}
        """;
    GeneratedDraft draft = generator(json).generate(new GenerateDraftInput("我的一生", STORY));

    assertThat(draft.title()).isNotEqualTo("只有后半段");
    assertThat(coverage(draft)).isEqualTo(withoutWhitespace(STORY));
    assertThat(withoutWhitespace(STORY)).contains(withoutWhitespace(draft.title()));
  }

  @Test
  void fallsBackWhenQuotesAreOutOfOrderOrRepeated() {
    String json =
        """
        {"title":"顺序错了","paragraphs":[
          {"text":"母亲在家做饭，等我们回来。","sourceQuote":"母亲在家做饭，等我们回来。","needsConfirmation":false},
          {"text":"小时候，我跟着父亲去城南电影院看电影，那天下着小雨。","sourceQuote":"小时候，我跟着父亲去城南电影院看电影，那天下着小雨。","needsConfirmation":false}
        ]}
        """;
    GeneratedDraft draft = generator(json).generate(new GenerateDraftInput("我的一生", STORY));

    assertThat(draft.title()).isNotEqualTo("顺序错了");
    assertThat(coverage(draft)).isEqualTo(withoutWhitespace(STORY));
  }

  @Test
  void fallsBackWhenAnyQuoteIsNotInStory() {
    String json =
        """
        {"title":"半真半假","paragraphs":[
          {"text":"我去了北京。","sourceQuote":"我去了北京","needsConfirmation":false},
          {"text":"剩下的","sourceQuote":"小时候，我跟着父亲去城南电影院看电影，那天下着小雨。母亲在家做饭，等我们回来。","needsConfirmation":false}
        ]}
        """;
    GeneratedDraft draft = generator(json).generate(new GenerateDraftInput("我的一生", STORY));

    assertThat(draft.title()).isNotEqualTo("半真半假");
    assertThat(coverage(draft)).isEqualTo(withoutWhitespace(STORY));
  }

  @Test
  void fallsBackWhenMoreThanFiveParagraphsAreNeededToCoverStory() {
    String story = "一。二。三。四。五。六。";
    String json =
        """
        {"title":"六段","paragraphs":[
          {"text":"一","sourceQuote":"一。","needsConfirmation":false},
          {"text":"二","sourceQuote":"二。","needsConfirmation":false},
          {"text":"三","sourceQuote":"三。","needsConfirmation":false},
          {"text":"四","sourceQuote":"四。","needsConfirmation":false},
          {"text":"五","sourceQuote":"五。","needsConfirmation":false},
          {"text":"六","sourceQuote":"六。","needsConfirmation":false}
        ]}
        """;
    GeneratedDraft draft = generator(json).generate(new GenerateDraftInput("我的一生", story));

    assertThat(draft.title()).isNotEqualTo("六段");
    assertThat(draft.paragraphs()).hasSizeLessThanOrEqualTo(5);
    assertThat(coverage(draft)).isEqualTo(withoutWhitespace(story));
  }

  @Test
  void fallsBackWhenAllQuotesInvalid() {
    String json =
        """
        {"title":"全是编的","paragraphs":[{"text":"我去了北京。","sourceQuote":"我去了北京","needsConfirmation":false}]}
        """;
    GeneratedDraft draft = generator(json).generate(new GenerateDraftInput("我的一生", STORY));

    assertThat(draft.title()).isNotEqualTo("全是编的");
    assertThat(draft.paragraphs()).isNotEmpty();
    assertThat(STORY).contains(draft.paragraphs().get(0).sourceQuote());
  }

  @Test
  void fallsBackOnInvalidJson() {
    GeneratedDraft draft = generator("不是 JSON").generate(new GenerateDraftInput("我的一生", STORY));

    assertThat(draft.paragraphs()).isNotEmpty();
    assertThat(STORY).contains(draft.paragraphs().get(0).sourceQuote());
  }

  @Test
  void marksUncertainParagraph() {
    String json =
        """
        {"title":"不确定","paragraphs":[{"text":"那年我大概十岁。","sourceQuote":"小时候，我跟着父亲去城南电影院看电影，那天下着小雨。母亲在家做饭，等我们回来。","needsConfirmation":true}]}
        """;
    GeneratedDraft draft = generator(json).generate(new GenerateDraftInput("我的一生", STORY));

    assertThat(draft.paragraphs().get(0).text()).isEqualTo(STORY + "[待确认]");
    assertThat(draft.paragraphs().get(0).needsConfirmation()).isTrue();
  }

  @Test
  void fallbackKeepsGreetingAndSingleCharacterSentences() {
    String story = "你好。我记得那一年。嗯。";
    String json =
        """
        {"title":"不完整","paragraphs":[{"text":"我记得那一年","sourceQuote":"我记得那一年","needsConfirmation":false}]}
        """;

    GeneratedDraft draft = generator(json).generate(new GenerateDraftInput("我的一生", story));

    assertThat(draft.title()).isEqualTo("我记得那一年");
    assertThat(coverage(draft)).isEqualTo(withoutWhitespace(story));
  }

  private static String coverage(GeneratedDraft draft) {
    String joined = draft.paragraphs().stream()
        .map(p -> p.sourceQuote().replace("[待确认]", ""))
        .reduce("", String::concat);
    return withoutWhitespace(joined);
  }

  private static String withoutWhitespace(String value) {
    return value.replaceAll("\\s+", "");
  }

  private LlmDraftGenerator generator(String answer) {
    return new LlmDraftGenerator(properties, (system, user, maxTokens) -> answer);
  }

  private static AiProperties properties() {
    AiProperties properties = new AiProperties();
    properties.setBaseUrl("https://api.deepseek.com/v1");
    properties.setApiKey("test-key");
    properties.setModel("deepseek-v4-flash");
    properties.setTimeout(Duration.ofSeconds(2));
    properties.setDraftTimeout(Duration.ofSeconds(5));
    return properties;
  }
}
