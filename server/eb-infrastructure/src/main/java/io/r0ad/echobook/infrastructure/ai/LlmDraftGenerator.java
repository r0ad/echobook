package io.r0ad.echobook.infrastructure.ai;

import com.fasterxml.jackson.databind.JsonNode;
import io.r0ad.echobook.application.draft.StubDraftGenerator;
import io.r0ad.echobook.domain.draft.DraftGenerator;
import io.r0ad.echobook.domain.draft.GenerateDraftInput;
import io.r0ad.echobook.domain.draft.GeneratedDraft;
import io.r0ad.echobook.domain.draft.GeneratedParagraph;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import java.util.ArrayList;
import java.util.List;

/**
 * 引用优先成稿：模型只整理不创作，每段必须带原文逐字 quote；服务端二次校验，坏段丢弃；
 * 全部不可用或调用失败时退回确定性成稿器，不返回空稿。
 *
 * <p>提示词版本：v1（2026-12）。
 */
public class LlmDraftGenerator implements DraftGenerator {

  private static final Logger log = LoggerFactory.getLogger(LlmDraftGenerator.class);

  static final int MAX_PARAGRAPHS = 5;
  static final int MAX_TITLE_CHARS = 80;
  static final int MAX_TOKENS = 1200;
  static final String CONFIRMATION_MARK = "[待确认]";

  static final String SYSTEM_PROMPT =
      """
      你是「回声册」的整理编辑。把讲述者的一段口述整理成可读的书面段落，但只整理、不创作。
      规则：
      1. 只使用原文里出现过的人名、地名、数字、时间、事件和对话；不确定的不要补。
      2. 每段必须带 sourceQuote，是原文中一段连续、逐字出现的话（不要加省略号、不要改写）。
      3. 保留第一人称与方言用词，不煽情、不拔高、不总结意义。
      4. 不确定的内容把 needsConfirmation 设为 true，并在 text 末尾加「[待确认]」。
      5. 输出 1–5 段，每段 80–400 字。
      只输出 JSON，不要解释、不要 markdown 围栏：
      {"title":"不超过 14 字的标题","paragraphs":[{"text":"...","sourceQuote":"...","needsConfirmation":false}]}
      """;

  private final AiProperties properties;
  private final ChatCompletionClient client;
  private final StubDraftGenerator fallback = new StubDraftGenerator();

  public LlmDraftGenerator(AiProperties properties, ChatCompletionClient client) {
    this.properties = properties;
    this.client = client;
  }

  @Override
  public GeneratedDraft generate(GenerateDraftInput input) {
    try {
      String answer = client.complete(SYSTEM_PROMPT, userContent(input), MAX_TOKENS);
      JsonNode root = OpenAiChatCompletionClient.parseJson(answer);
      String title = root.path("title").asText("").strip();
      JsonNode nodes = root.path("paragraphs");
      List<GeneratedParagraph> paragraphs = new ArrayList<>();
      if (nodes.isArray()) {
        for (JsonNode node : nodes) {
          if (paragraphs.size() == MAX_PARAGRAPHS) {
            break;
          }
          GeneratedParagraph paragraph = toParagraph(node, input.storyContent());
          if (paragraph != null) {
            paragraphs.add(paragraph);
          }
        }
      }
      if (paragraphs.isEmpty()) {
        return fallback.generate(input);
      }
      return new GeneratedDraft(titleOf(title, paragraphs), paragraphs);
    } catch (RuntimeException e) {
      log.warn(
          "draft generator fallback model={} reason={}: {}",
          properties.getModel(),
          e.getClass().getSimpleName(),
          e.getMessage());
      return fallback.generate(input);
    }
  }

  private static GeneratedParagraph toParagraph(JsonNode node, String story) {
    String text = node.path("text").asText("").strip();
    String quote = node.path("sourceQuote").asText("").strip();
    if (text.isEmpty() || quote.isEmpty() || !story.contains(quote)) {
      return null;
    }
    boolean needsConfirmation = node.path("needsConfirmation").asBoolean(false);
    if (needsConfirmation && !text.endsWith(CONFIRMATION_MARK)) {
      text = text + CONFIRMATION_MARK;
    }
    return new GeneratedParagraph(text, quote, needsConfirmation);
  }

  private static String titleOf(String title, List<GeneratedParagraph> paragraphs) {
    String candidate = title.isBlank() ? paragraphs.get(0).text() : title;
    candidate = candidate.strip();
    int cut = candidate.length();
    for (int i = 0; i < candidate.length(); i++) {
      if ("。！？!?；;，,\n".indexOf(candidate.charAt(i)) >= 0) {
        cut = i;
        break;
      }
    }
    candidate = candidate.substring(0, Math.min(cut, MAX_TITLE_CHARS)).strip();
    return candidate.isEmpty() ? "一段往事" : candidate;
  }

  static String userContent(GenerateDraftInput input) {
    return "书名：" + input.bookTitle() + "\n讲述原文：\n" + input.storyContent();
  }
}
