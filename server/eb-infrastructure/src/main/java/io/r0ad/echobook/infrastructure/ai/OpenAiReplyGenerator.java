package io.r0ad.echobook.infrastructure.ai;

import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;
import io.r0ad.echobook.domain.conversation.ReplyGenerator;
import java.net.http.HttpClient;
import java.time.Duration;
import java.util.List;
import java.util.Map;
import org.springframework.http.MediaType;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.web.client.RestClient;

/** OpenAI 兼容 chat/completions 的追问实现；失败一律返回 [降级] 回复，不抛给上层。 */
public class OpenAiReplyGenerator implements ReplyGenerator {

  private static final ObjectMapper MAPPER = new ObjectMapper();
  private static final String FALLBACK_PREFIX = "[降级] ";
  private static final int MAX_REPLY_CHARS = 2000;

  private static final String SYSTEM_PROMPT =
      """
      你是「回声册」的访谈助手，帮一位长辈把亲历讲清楚。
      只问一个问题，40 个汉字以内；必须引用对方刚说到的具体细节（人名、地点、物件、时间）；
      不要问“为什么”“你有什么感受”，不要总结，不要说教，不要编造对方没说过的事；
      不要追问政治、宗教、疾病创伤。对方明显不想说时，问一个更轻的邻接问题。
      只输出这一个问题，不要带引号、不要带“问：”。
      """;

  private final RestClient client;
  private final String model;
  private final String apiKey;

  public OpenAiReplyGenerator(AiProperties properties, RestClient.Builder builder) {
    HttpClient httpClient = HttpClient.newBuilder().connectTimeout(properties.getTimeout()).build();
    JdkClientHttpRequestFactory factory = new JdkClientHttpRequestFactory(httpClient);
    Duration timeout = properties.getTimeout();
    factory.setReadTimeout(timeout);
    this.client = builder.baseUrl(properties.getBaseUrl()).requestFactory(factory).build();
    this.model = properties.getModel();
    this.apiKey = properties.getApiKey();
  }

  @Override
  public Reply generate(Prompt prompt) {
    try {
      Map<String, Object> body =
          Map.of(
              "model",
              model,
              "messages",
              List.of(
                  Map.of("role", "system", "content", SYSTEM_PROMPT),
                  Map.of("role", "user", "content", userContent(prompt))),
              "max_tokens",
              200,
              "temperature",
              0.7,
              "stream",
              false);
      JsonNode response =
          client
              .post()
              .uri("/chat/completions")
              .header("Authorization", "Bearer " + apiKey)
              .contentType(MediaType.APPLICATION_JSON)
              .body(body)
              .retrieve()
              .body(JsonNode.class);
      String text =
          response == null
              ? ""
              : response.path("choices").path(0).path("message").path("content").asText("").strip();
      if (text.isEmpty()) {
        return fallback(prompt);
      }
      if (text.length() > MAX_REPLY_CHARS) {
        text = text.substring(0, MAX_REPLY_CHARS);
      }
      return new Reply(text, false, model);
    } catch (RuntimeException e) {
      return fallback(prompt);
    }
  }

  private static String userContent(Prompt prompt) {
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

  private static Reply fallback(Prompt prompt) {
    String quote =
        prompt.recentStories().isEmpty() ? "" : quoteFrom(prompt.recentStories().get(0));
    if (quote.isEmpty()) {
      return Reply.fallback(FALLBACK_PREFIX + "我先记下你说的这段。愿意从最早的记忆讲起吗？");
    }
    return Reply.fallback(
        FALLBACK_PREFIX + "我先记下你说的这段。可以再讲讲「" + quote + "」当时的样子吗？");
  }

  private static String quoteFrom(String content) {
    String stripped = content == null ? "" : content.strip();
    if (stripped.isEmpty()) {
      return "";
    }
    int start = Math.max(0, stripped.length() - 8);
    String tail = stripped.substring(start);
    while (!tail.isEmpty() && "，。！？、；：“”‘’…".indexOf(tail.charAt(tail.length() - 1)) >= 0) {
      tail = tail.substring(0, tail.length() - 1);
    }
    return tail.length() >= 2 ? tail : "";
  }
}
