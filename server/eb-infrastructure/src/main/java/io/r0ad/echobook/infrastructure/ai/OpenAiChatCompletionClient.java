package io.r0ad.echobook.infrastructure.ai;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.net.http.HttpClient;
import java.time.Duration;
import java.util.List;
import java.util.Map;
import org.springframework.http.MediaType;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.web.client.RestClient;

/** OpenAI 兼容 chat/completions 的非流式客户端；错误统一转 AiUnavailableException。 */
public class OpenAiChatCompletionClient implements ChatCompletionClient {

  private static final ObjectMapper MAPPER = new ObjectMapper();

  private final RestClient client;
  private final String model;
  private final String apiKey;

  public OpenAiChatCompletionClient(AiProperties properties, RestClient.Builder builder) {
    this(properties, builder, properties.getTimeout());
  }

  public OpenAiChatCompletionClient(
      AiProperties properties, RestClient.Builder builder, Duration timeout) {
    HttpClient httpClient = HttpClient.newBuilder().connectTimeout(timeout).build();
    JdkClientHttpRequestFactory factory = new JdkClientHttpRequestFactory(httpClient);
    factory.setReadTimeout(timeout);
    this.client = builder.baseUrl(properties.getBaseUrl()).requestFactory(factory).build();
    this.model = properties.getModel();
    this.apiKey = properties.getApiKey();
  }

  @Override
  public String complete(String systemPrompt, String userPrompt, int maxTokens) {
    if (apiKey == null || apiKey.isBlank()) {
      throw new AiUnavailableException("api key missing");
    }
    try {
      Map<String, Object> body =
          Map.of(
              "model",
              model,
              "messages",
              List.of(
                  Map.of("role", "system", "content", systemPrompt),
                  Map.of("role", "user", "content", userPrompt)),
              "max_tokens",
              maxTokens,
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
        throw new AiUnavailableException("empty completion");
      }
      return text;
    } catch (AiUnavailableException e) {
      throw e;
    } catch (RuntimeException e) {
      throw new AiUnavailableException("chat completion failed", e);
    }
  }

  /** 供 JSON 生成器复用：剥掉模型偶尔带上的 ```json 围栏。 */
  static String stripFence(String text) {
    String stripped = text.strip();
    if (!stripped.startsWith("```")) {
      return stripped;
    }
    int firstNewline = stripped.indexOf('\n');
    int lastFence = stripped.lastIndexOf("```");
    if (firstNewline < 0 || lastFence <= firstNewline) {
      return stripped;
    }
    return stripped.substring(firstNewline + 1, lastFence).strip();
  }

  static JsonNode parseJson(String text) {
    try {
      return MAPPER.readTree(stripFence(text));
    } catch (Exception e) {
      throw new AiUnavailableException("invalid json from model", e);
    }
  }
}
