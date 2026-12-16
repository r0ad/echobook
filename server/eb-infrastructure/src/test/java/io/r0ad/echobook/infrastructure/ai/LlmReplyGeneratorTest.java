package io.r0ad.echobook.infrastructure.ai;

import static org.assertj.core.api.Assertions.assertThat;

import io.r0ad.echobook.domain.conversation.ReplyGenerator.Prompt;
import io.r0ad.echobook.domain.conversation.ReplyGenerator.Reply;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.Test;

class LlmReplyGeneratorTest {

  private final AiProperties properties = properties();

  @Test
  void returnsModelQuestionWhenClientSucceeds() {
    LlmReplyGenerator generator =
        new LlmReplyGenerator(properties, (system, user, maxTokens) -> "那天从城南电影院出来，天是不是已经黑了？");

    Reply reply =
        generator.generate(new Prompt("我的一生", List.of("小时候跟父亲去城南电影院看电影。"), "后来呢", 0));

    assertThat(reply.fallback()).isFalse();
    assertThat(reply.model()).isEqualTo("deepseek-v4-flash");
    assertThat(reply.text()).contains("城南电影院");
    assertThat(reply.text()).endsWith("？");
  }

  @Test
  void retriesWithBiggerBudgetWhenFirstAnswerIsBlank() {
    AtomicInteger calls = new AtomicInteger();
    List<Integer> budgets = new ArrayList<>();
    LlmReplyGenerator generator =
        new LlmReplyGenerator(
            properties,
            (system, user, maxTokens) -> {
              budgets.add(maxTokens);
              return calls.getAndIncrement() == 0 ? "" : "那你母亲那天在家做什么？";
            });

    Reply reply =
        generator.generate(new Prompt("我的一生", List.of("小时候跟父亲去城南电影院看电影。"), "后来呢", 0));

    assertThat(reply.fallback()).isFalse();
    assertThat(reply.text()).contains("母亲");
    assertThat(budgets).containsExactly(1000, 2000);
  }

  @Test
  void degradesWhenClientThrows() {
    LlmReplyGenerator generator =
        new LlmReplyGenerator(
            properties,
            (system, user, maxTokens) -> {
              throw new AiUnavailableException("timeout");
            });

    Reply reply =
        generator.generate(new Prompt("我的一生", List.of("小时候跟父亲去城南电影院看电影。"), "后来呢", 0));

    assertThat(reply.fallback()).isTrue();
    assertThat(reply.text()).startsWith("[降级] ");
    assertThat(reply.text()).contains("电影院");
  }

  @Test
  void includesPriorSessionSummaryInUserPrompt() {
    java.util.concurrent.atomic.AtomicReference<String> lastUser = new java.util.concurrent.atomic.AtomicReference<>();
    LlmReplyGenerator generator =
        new LlmReplyGenerator(
            properties,
            (system, user, maxTokens) -> {
              lastUser.set(user);
              return "那后来呢？";
            });

    generator.generate(
        new Prompt("我的一生", List.of("一段讲述。"), "接着讲", 0, "那年我十岁，住在城南"));

    assertThat(lastUser.get()).contains("上次会话摘要").contains("那年我十岁，住在城南");
  }

  @Test
  void degradesOnBlankAnswer() {
    LlmReplyGenerator generator = new LlmReplyGenerator(properties, (system, user, maxTokens) -> "  ");

    Reply reply = generator.generate(new Prompt("我的一生", List.of("一段讲述。"), "再说说", 0));

    assertThat(reply.fallback()).isTrue();
    assertThat(reply.text()).startsWith("[降级] ");
  }

  @Test
  void truncatesOverlongAnswer() {
    String longAnswer = "这是问题？".repeat(500);
    LlmReplyGenerator generator = new LlmReplyGenerator(properties, (system, user, maxTokens) -> longAnswer);

    Reply reply = generator.generate(new Prompt("我的一生", List.of(), "再说说", 0));

    assertThat(reply.text().length()).isLessThanOrEqualTo(2000);
    assertThat(reply.fallback()).isFalse();
  }

  @Test
  void includesConfirmedMemoriesInUserContent() {
    List<String> prompts = new ArrayList<>();
    LlmReplyGenerator generator =
        new LlmReplyGenerator(
            properties,
            (system, user, maxTokens) -> {
              prompts.add(user);
              return "后来再去过城南电影院吗？";
            });

    generator.generate(
        new Prompt(
            "我的一生",
            List.of("小时候去城南电影院看电影。"),
            "后来呢",
            1,
            List.of("[地点] 城南电影院 — 出处：讲述 story-1「去城南电影院看电影」")));

    assertThat(prompts).hasSize(1);
    assertThat(prompts.get(0))
        .contains("这本书里已确认的记忆（仅作为事实，不要编造）：")
        .contains("- [地点] 城南电影院 — 出处：讲述 story-1「去城南电影院看电影」")
        .contains("对方刚说：后来呢");
  }

  @Test
  void omitsMemoryBlockWhenNoConfirmedMemory() {
    List<String> prompts = new ArrayList<>();
    LlmReplyGenerator generator =
        new LlmReplyGenerator(
            properties,
            (system, user, maxTokens) -> {
              prompts.add(user);
              return "后来呢？";
            });

    generator.generate(new Prompt("我的一生", List.of(), "后来呢", 1));

    assertThat(prompts).hasSize(1);
    assertThat(prompts.get(0)).doesNotContain("已确认的记忆");
  }

  private static AiProperties properties() {
    AiProperties properties = new AiProperties();
    properties.setBaseUrl("https://api.deepseek.com/v1");
    properties.setApiKey("test-key");
    properties.setModel("deepseek-v4-flash");
    properties.setTimeout(Duration.ofSeconds(2));
    return properties;
  }
}
