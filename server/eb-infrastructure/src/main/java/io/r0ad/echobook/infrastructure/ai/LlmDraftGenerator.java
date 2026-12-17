package io.r0ad.echobook.infrastructure.ai;

import tools.jackson.databind.JsonNode;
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
      你是「回声册」的分段编辑。把讲述者的一段口述按原文顺序分成可读的段落，只分段、不改写。
      规则：
      1. 全部段落必须按顺序覆盖原文从第一个字到最后一个字的全部内容，不得省略开头、结尾、问候、称呼或任何一句话。
      2. 相邻段落的 sourceQuote 必须能在原文中依次无缝拼接；除空白外，不得跳过、重复或调换任何字符。
      3. 每段 sourceQuote 是原文中一段连续、逐字出现的话（不要加省略号、不要改写）。
      4. 保留第一人称与方言用词，不增删人物、地点、数字、事件和对话，不煽情、不拔高、不总结意义。
      5. 输出 1–5 段；原文较长时也必须用不超过 5 段完整覆盖，不得只摘取一部分。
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
      List<GeneratedParagraph> paragraphs =
          parseCompleteParagraphs(root.path("paragraphs"), input.storyContent());
      if (paragraphs == null) {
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

  /**
   * 模型只负责分段：按顺序从原文取出连续片段，所有段合起来必须覆盖全文。
   * 任一缺口、乱序、越界或段数超限都整份拒绝，避免保存残缺或被改写的成稿。
   */
  private static List<GeneratedParagraph> parseCompleteParagraphs(JsonNode nodes, String story) {
    if (!nodes.isArray() || nodes.isEmpty() || nodes.size() > MAX_PARAGRAPHS) {
      return null;
    }
    List<GeneratedParagraph> paragraphs = new ArrayList<>();
    int cursor = 0;
    for (JsonNode node : nodes) {
      String quote = node.path("sourceQuote").asText("").strip();
      if (quote.isEmpty()) {
        return null;
      }
      int start = story.indexOf(quote, cursor);
      if (start < 0 || !onlyWhitespace(story, cursor, start)) {
        return null;
      }
      cursor = start + quote.length();
      boolean needsConfirmation = node.path("needsConfirmation").asBoolean(false);
      String text = quote;
      if (needsConfirmation && !text.endsWith(CONFIRMATION_MARK)) {
        text = text + CONFIRMATION_MARK;
      }
      paragraphs.add(new GeneratedParagraph(text, quote, needsConfirmation));
    }
    if (!onlyWhitespace(story, cursor, story.length())) {
      return null;
    }
    return paragraphs;
  }

  private static boolean onlyWhitespace(String value, int start, int end) {
    for (int i = start; i < end; i++) {
      if (!Character.isWhitespace(value.charAt(i))) {
        return false;
      }
    }
    return true;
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
