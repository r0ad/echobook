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
 * 真实模型冒烟：需要 DEEPSEEK_API_KEY，默认被 surefire 的 excludedGroups=real-llm 排除。
 * 运行：DEEPSEEK_API_KEY=... ./mvnw -B -pl eb-bootstrap -Dgroups=real-llm -DexcludedGroups= -Dtest=RealLlmSmokeTest test
 */
@Tag("real-llm")
@EnabledIfEnvironmentVariable(named = "DEEPSEEK_API_KEY", matches = ".+")
@SpringBootTest(
    webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT,
    properties = {
      "echobook.ai.api-key=${DEEPSEEK_API_KEY}",
      "echobook.ai.base-url=https://api.deepseek.com/v1",
      "echobook.ai.model=deepseek-v4-flash"
    })
@ActiveProfiles("test")
class RealLlmSmokeTest {

  @LocalServerPort private int port;

  @Autowired private ObjectMapper objectMapper;

  private final HttpClient http = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(5)).build();

  @Test
  void deepseekRepliesWithoutFallingBack() throws Exception {
    JsonNode book = post("/api/v1/books", "{\"title\":\"真实模型冒烟\",\"subtitle\":\"smoke\"}", 201);
    String bookId = book.at("/data/id").asText();

    post(
        "/api/v1/books/" + bookId + "/stories",
        "{\"content\":\"小时候最难忘的事，是跟着父亲去城南电影院\",\"status\":\"done\"}",
        201);

    String conversationId =
        post("/api/v1/books/" + bookId + "/conversations", "{}", 201).at("/data/id").asText();

    JsonNode turn =
        post(
            "/api/v1/conversations/" + conversationId + "/messages",
            "{\"content\":\"那家电影院后来拆了\"}",
            201);

    String reply = turn.at("/data/reply/content").asText();
    System.out.println("real-llm reply: " + reply);
    assertThat(reply).isNotBlank();
    assertThat(reply).doesNotContain("[降级]");
  }

  private JsonNode post(String path, String body, int expectedStatus) throws Exception {
    HttpRequest request =
        HttpRequest.newBuilder(URI.create("http://localhost:" + port + path))
            .header("Content-Type", "application/json")
            .header("X-Demo-User", DevLiteSeed.DEMO_EMAIL)
            .POST(HttpRequest.BodyPublishers.ofString(body, StandardCharsets.UTF_8))
            .timeout(Duration.ofSeconds(60))
            .build();
    HttpResponse<String> response = http.send(request, HttpResponse.BodyHandlers.ofString());
    assertThat(response.statusCode()).as("POST %s -> %s", path, response.body()).isEqualTo(expectedStatus);
    return objectMapper.readTree(response.body());
  }
}
