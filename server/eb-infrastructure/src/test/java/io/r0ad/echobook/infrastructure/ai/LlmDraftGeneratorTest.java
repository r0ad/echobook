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
  void parsesValidJsonAndKeepsVerbatimQuotes() {
    String json =
        """
        {"title":"城南电影院","paragraphs":[
          {"text":"小时候，我跟着父亲去城南电影院看电影。","sourceQuote":"我跟着父亲去城南电影院看电影","needsConfirmation":false},
          {"text":"母亲在家做饭，等我们回来。","sourceQuote":"母亲在家做饭，等我们回来","needsConfirmation":false}
        ]}
        """;
    LlmDraftGenerator generator = generator(json);

    GeneratedDraft draft = generator.generate(new GenerateDraftInput("我的一生", STORY));

    assertThat(draft.title()).isEqualTo("城南电影院");
    assertThat(draft.paragraphs()).hasSize(2);
    assertThat(draft.paragraphs().get(0).sourceQuote())
        .isEqualTo("我跟着父亲去城南电影院看电影");
  }

  @Test
  void stripsMarkdownFence() {
    String json =
        """
        ```json
        {"title":"一场雨","paragraphs":[{"text":"那天下着小雨。","sourceQuote":"那天下着小雨","needsConfirmation":false}]}
        ```
        """;
    GeneratedDraft draft = generator(json).generate(new GenerateDraftInput("我的一生", STORY));

    assertThat(draft.title()).isEqualTo("一场雨");
    assertThat(draft.paragraphs()).hasSize(1);
  }

  @Test
  void dropsParagraphsWhoseQuoteIsNotInStory() {
    String json =
        """
        {"title":"半真半假","paragraphs":[
          {"text":"我去了北京。","sourceQuote":"我去了北京","needsConfirmation":false},
          {"text":"那天下着小雨。","sourceQuote":"那天下着小雨","needsConfirmation":false}
        ]}
        """;
    GeneratedDraft draft = generator(json).generate(new GenerateDraftInput("我的一生", STORY));

    assertThat(draft.paragraphs()).hasSize(1);
    assertThat(draft.paragraphs().get(0).sourceQuote()).isEqualTo("那天下着小雨");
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
        {"title":"不确定","paragraphs":[{"text":"那年我大概十岁。","sourceQuote":"那天下着小雨","needsConfirmation":true}]}
        """;
    GeneratedDraft draft = generator(json).generate(new GenerateDraftInput("我的一生", STORY));

    assertThat(draft.paragraphs().get(0).text()).endsWith("[待确认]");
    assertThat(draft.paragraphs().get(0).needsConfirmation()).isTrue();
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
