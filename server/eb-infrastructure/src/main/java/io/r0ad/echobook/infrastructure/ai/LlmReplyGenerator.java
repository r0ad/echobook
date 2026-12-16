package io.r0ad.echobook.infrastructure.ai;

import io.r0ad.echobook.domain.conversation.ReplyGenerator;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * 真实模型追问：提示词要求只问一个问题；任何失败都退回确定性追问并加 [降级] 前缀。
 *
 * <p>提示词版本：v1（2026-12），与 docs/05 的追问契约一致。
 */
public class LlmReplyGenerator implements ReplyGenerator {

  private static final Logger log = LoggerFactory.getLogger(LlmReplyGenerator.class);

  static final String FALLBACK_PREFIX = "[降级] ";
  static final int MAX_REPLY_CHARS = 2000;
  static final int MAX_TOKENS = 1000;
  static final int RETRY_TOKENS = 2000;

  static final String SYSTEM_PROMPT =
      """
      你是「回声册」的访谈助手，帮一位长辈把亲历讲清楚。
      只问一个问题，40 个汉字以内；必须引用对方刚说到的具体细节（人名、地点、物件、时间）；
      不要问“为什么”“你有什么感受”，不要总结，不要说教，不要编造对方没说过的事；
      不要追问政治、宗教、疾病创伤。对方明显不想说时，问一个更轻的邻接问题。
      只输出这一个问题，不要带引号、不要带“问：”。
      """;

  private final AiProperties properties;
  private final ChatCompletionClient client;
  private final StubReplyGenerator stub = new StubReplyGenerator();

  public LlmReplyGenerator(AiProperties properties, ChatCompletionClient client) {
    this.properties = properties;
    this.client = client;
  }

  @Override
  public Reply generate(Prompt prompt) {
    try {
      String text = client.complete(SYSTEM_PROMPT, userContent(prompt), MAX_TOKENS);
      if (text == null || text.isBlank()) {
        // 推理型模型（deepseek-v4-flash）会先用 reasoning_content 吃掉预算，
        // 首次为空通常是 finish_reason=length，而不是模型不会回答；提高预算再试一次。
        text = client.complete(SYSTEM_PROMPT, userContent(prompt), RETRY_TOKENS);
      }
      if (text == null || text.isBlank()) {
        throw new AiUnavailableException("empty completion");
      }
      return new Reply(truncate(text.strip()), false, properties.getModel());
    } catch (RuntimeException e) {
      log.warn(
          "reply generator fallback model={} reason={}: {}",
          properties.getModel(),
          e.getClass().getSimpleName(),
          e.getMessage());
      Reply fallback = stub.generate(prompt);
      return Reply.fallback(FALLBACK_PREFIX + fallback.text());
    }
  }

  private static String truncate(String text) {
    if (text.length() <= MAX_REPLY_CHARS) {
      return text;
    }
    return text.substring(0, MAX_REPLY_CHARS);
  }

  static String userContent(Prompt prompt) {
    StringBuilder sb = new StringBuilder();
    sb.append("书名：").append(prompt.bookTitle()).append('\n');
    if (!prompt.priorSummary().isBlank()) {
      sb.append("上次会话摘要（用户原话，仅用于续接，不要复述成新事实）：")
          .append(prompt.priorSummary())
          .append('\n');
    }
    if (!prompt.recentStories().isEmpty()) {
      sb.append("对方最近讲的几段（按时间倒序）：\n");
      for (String story : prompt.recentStories()) {
        sb.append("- ").append(story).append('\n');
      }
    } else {
      sb.append("对方还没有写过完整的一段。\n");
    }
    if (!prompt.memoryContext().isEmpty()) {
      sb.append("这本书里已确认的记忆（仅作为事实，不要编造）：\n");
      for (String memory : prompt.memoryContext()) {
        sb.append("- ").append(memory).append('\n');
      }
    }
    sb.append("对方刚说：").append(prompt.userMessage());
    return sb.toString();
  }
}
