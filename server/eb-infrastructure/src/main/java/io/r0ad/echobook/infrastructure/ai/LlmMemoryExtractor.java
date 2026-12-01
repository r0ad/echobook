package io.r0ad.echobook.infrastructure.ai;

import com.fasterxml.jackson.databind.JsonNode;
import io.r0ad.echobook.application.memory.RuleBasedMemoryExtractor;
import io.r0ad.echobook.domain.memory.CandidateMemory;
import io.r0ad.echobook.domain.memory.ExtractionInput;
import io.r0ad.echobook.domain.memory.MemoryExtractor;
import io.r0ad.echobook.domain.memory.MemoryType;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 真实模型记忆抽取：四类实体、逐字 quote 校验；失败或全部无效时退回规则抽取，不阻塞讲述。
 *
 * <p>提示词版本：v1（2026-12）。
 */
public class LlmMemoryExtractor implements MemoryExtractor {

  private static final Logger log = LoggerFactory.getLogger(LlmMemoryExtractor.class);

  static final int MAX_CANDIDATES = 20;
  static final int MAX_TOKENS = 1000;
  static final int MAX_VALUE_CHARS = 200;
  static final int MAX_QUOTE_CHARS = 1000;

  static final String SYSTEM_PROMPT =
      """
      你是「回声册」的记忆整理助手。从一段口述里抽取可核对的事实线索，宁少勿错。
      只抽四类：PERSON（人物）、PLACE（地点）、EVENT（事件）、QUESTION（讲述者自己提出、尚未回答的问题）。
      每条必须带 quote：原文中一段连续、逐字出现的话，禁止改写、省略或补字。
      不要抽取泛称（如“大家”“有人”），不要推断关系，不要编造。
      最多 20 条。只输出 JSON，不要 markdown：
      {"memories":[{"type":"PERSON|PLACE|EVENT|QUESTION","value":"...","quote":"..."}]}
      """;

  private final AiProperties properties;
  private final ChatCompletionClient client;
  private final RuleBasedMemoryExtractor fallback = new RuleBasedMemoryExtractor();

  public LlmMemoryExtractor(AiProperties properties, ChatCompletionClient client) {
    this.properties = properties;
    this.client = client;
  }

  @Override
  public List<CandidateMemory> extract(ExtractionInput input) {
    try {
      String answer = client.complete(SYSTEM_PROMPT, userContent(input), MAX_TOKENS);
      JsonNode root = OpenAiChatCompletionClient.parseJson(answer);
      JsonNode nodes = root.path("memories");
      Map<String, CandidateMemory> byKey = new LinkedHashMap<>();
      if (nodes.isArray()) {
        for (JsonNode node : nodes) {
          if (byKey.size() == MAX_CANDIDATES) {
            break;
          }
          CandidateMemory candidate = toCandidate(node, input.storyContent());
          if (candidate != null) {
            byKey.putIfAbsent(
                candidate.type() + "|" + candidate.normalizedValue(), candidate);
          }
        }
      }
      return new ArrayList<>(byKey.values());
    } catch (RuntimeException e) {
      log.warn(
          "memory extractor fallback model={} reason={}: {}",
          properties.getModel(),
          e.getClass().getSimpleName(),
          e.getMessage());
      return fallback.extract(input);
    }
  }

  private static CandidateMemory toCandidate(JsonNode node, String story) {
    String rawType = node.path("type").asText("").strip().toUpperCase();
    String value = node.path("value").asText("").strip();
    String quote = node.path("quote").asText("").strip();
    if (value.isEmpty() || quote.isEmpty() || value.length() > MAX_VALUE_CHARS) {
      return null;
    }
    if (quote.length() > MAX_QUOTE_CHARS || !story.contains(quote)) {
      return null;
    }
    MemoryType type;
    try {
      type = MemoryType.valueOf(rawType);
    } catch (IllegalArgumentException e) {
      return null;
    }
    return new CandidateMemory(type, value, quote);
  }

  static String userContent(ExtractionInput input) {
    return "书名：" + input.bookTitle() + "\n讲述原文：\n" + input.storyContent();
  }
}
