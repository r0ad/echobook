package io.r0ad.echobook.bootstrap;

import static org.assertj.core.api.Assertions.assertThat;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.test.context.ActiveProfiles;

/**
 * 真实模型的 AI 三链路冒烟：追问、成稿、记忆。缺 DEEPSEEK_API_KEY 时跳过，不影响常规 verify。
 *
 * <p>运行：set -a; . ../.env; set +a; ./mvnw -B -pl eb-bootstrap -am test \
 * -Dtest=RealLlmAiE2ETest -Dsurefire.excludedGroups= -Dgroups=real-llm
 */
@Tag("real-llm")
@EnabledIfEnvironmentVariable(named = "DEEPSEEK_API_KEY", matches = ".+")
@SpringBootTest(
    webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT,
    properties = {
      "echobook.ai.api-key=${DEEPSEEK_API_KEY}",
      "echobook.ai.base-url=https://api.deepseek.com/v1",
      "echobook.ai.model=deepseek-v4-flash",
      "echobook.ai.timeout=15s",
      "echobook.ai.draft-timeout=40s"
    })
@ActiveProfiles("test")
class RealLlmAiE2ETest {

  private static final String STORY =
      "小时候，我跟着父亲去城南电影院看电影，那天下着小雨。母亲在家做饭，等我们回来。";

  @LocalServerPort private int port;

  @Autowired private ObjectMapper objectMapper;

  private final HttpClient http =
      HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(5)).build();

  @Test
  void realModelHandlesConversationDraftAndMemory() throws Exception {
    String bookId =
        postJson("/api/v1/books", "{\"title\":\"真实 AI 冒烟\"}", 201).at("/data/id").asText();
    String storyId =
        postJson(
                "/api/v1/books/" + bookId + "/stories",
                objectMapper.writeValueAsString(
                    java.util.Map.of("content", STORY, "status", "done")),
                201)
            .at("/data/id")
            .asText();

    String conversationId =
        postJson("/api/v1/books/" + bookId + "/conversations", "{}", 201)
            .at("/data/id")
            .asText();
    JsonNode turn =
        postJson(
            "/api/v1/conversations/" + conversationId + "/messages",
            "{\"content\":\"那家电影院后来拆了\"}",
            201);
    String reply = turn.at("/data/reply/content").asText();
    assertThat(reply).isNotBlank();
    assertThat(reply).as("真实模型不应降级：%s", reply).doesNotStartWith("[降级]");

    JsonNode draft = postJson("/api/v1/stories/" + storyId + ":generate-draft", "", 200);
    JsonNode paragraphs = draft.at("/data/paragraphs");
    assertThat(paragraphs.size()).isGreaterThan(0);
    for (JsonNode paragraph : paragraphs) {
      assertThat(STORY).contains(paragraph.at("/sourceQuote").asText());
    }

    JsonNode memories = postJson("/api/v1/stories/" + storyId + ":extract-memories", "", 200);
    assertThat(memories.at("/data").size()).isGreaterThan(0);
    for (JsonNode memory : memories.at("/data")) {
      String quote = memory.at("/quote").asText();
      assertThat(STORY).contains(quote);
      assertThat(memory.at("/status").asText()).isEqualTo("pending");
    }
  }

  private JsonNode postJson(String path, String body, int expectedStatus) throws Exception {
    HttpRequest request =
        HttpRequest.newBuilder(URI.create("http://localhost:" + port + path))
            .header("Content-Type", "application/json")
            .header("X-Demo-User", DevLiteSeed.DEMO_EMAIL)
            .POST(HttpRequest.BodyPublishers.ofString(body, StandardCharsets.UTF_8))
            .timeout(Duration.ofSeconds(60))
            .build();
    HttpResponse<String> response = http.send(request, HttpResponse.BodyHandlers.ofString());
    assertThat(response.statusCode()).as("POST %s -> %s", path, response.body())
        .isEqualTo(expectedStatus);
    return objectMapper.readTree(response.body());
  }
}
