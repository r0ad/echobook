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
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.test.context.ActiveProfiles;

/**
 * 成稿切片的真实 HTTP 验收：建书 → 讲述 → 生成成稿 → 逐字出处 → 再生成成版本 → 旧版可查。
 * 生成走确定性 stub，保证可重复。
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@ActiveProfiles("test")
class DraftE2ETest {

  private static final String CONTENT =
      "小时候最难忘的事，是跟着父亲去城南电影院。那天下着小雨，我们提前到了。父亲买了两个肉包子。";

  @LocalServerPort private int port;

  @Autowired private ObjectMapper objectMapper;

  private final HttpClient http =
      HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(5)).build();

  @Test
  void draftTraversesGenerationProvenanceAndVersioning() throws Exception {
    JsonNode book = post("/api/v1/books", "{\"title\":\"我的一生\"}", 201, DevLiteSeed.DEMO_EMAIL);
    String bookId = book.at("/data/id").asText();

    JsonNode story =
        post(
            "/api/v1/books/" + bookId + "/stories",
            "{\"content\":\"" + CONTENT + "\",\"status\":\"done\"}",
            201,
            DevLiteSeed.DEMO_EMAIL);
    String storyId = story.at("/data/id").asText();

    JsonNode first =
        post(
            "/api/v1/stories/" + storyId + ":generate-draft", "", 200, DevLiteSeed.DEMO_EMAIL);
    JsonNode firstData = first.at("/data");
    assertThat(firstData.at("/version").asInt()).isEqualTo(1);
    assertThat(firstData.at("/status").asText()).isEqualTo("DRAFT");
    assertThat(firstData.at("/title").asText()).isNotBlank();
    JsonNode paragraphs = firstData.at("/paragraphs");
    assertThat(paragraphs.size()).isGreaterThanOrEqualTo(1);
    for (JsonNode paragraph : paragraphs) {
      String quote = paragraph.at("/sourceQuote").asText();
      assertThat(CONTENT).contains(quote);
      assertThat(paragraph.at("/needsConfirmation").asBoolean()).isFalse();
    }

    String firstDraftId = firstData.at("/id").asText();
    JsonNode second =
        post(
            "/api/v1/stories/" + storyId + ":generate-draft", "", 200, DevLiteSeed.DEMO_EMAIL);
    assertThat(second.at("/data/version").asInt()).isEqualTo(2);

    HttpResponse<String> old = get("/api/v1/drafts/" + firstDraftId);
    assertThat(old.statusCode()).isEqualTo(200);
    assertThat(objectMapper.readTree(old.body()).at("/data/version").asInt()).isEqualTo(1);

    HttpResponse<String> versions = get("/api/v1/stories/" + storyId + "/drafts");
    assertThat(versions.statusCode()).isEqualTo(200);
    JsonNode list = objectMapper.readTree(versions.body()).at("/data");
    assertThat(list.size()).isEqualTo(2);
    assertThat(list.get(0).at("/version").asInt()).isEqualTo(2);
    assertThat(list.get(1).at("/version").asInt()).isEqualTo(1);
  }

  @Test
  void unknownUserCannotGenerate() throws Exception {
    JsonNode response =
        post("/api/v1/stories/any:generate-draft", "", 401, "nobody@echobook.local");
    assertThat(response.at("/code").asText()).isEqualTo("EB-40101");
  }

  private JsonNode post(String path, String body, int expected, String email) throws Exception {
    HttpRequest.Builder builder =
        HttpRequest.newBuilder(URI.create("http://localhost:" + port + path))
            .timeout(Duration.ofSeconds(15))
            .header("Content-Type", "application/json")
            .POST(HttpRequest.BodyPublishers.ofString(body, StandardCharsets.UTF_8));
    if (email != null) {
      builder.header("X-Demo-User", email);
    }
    HttpResponse<String> response =
        http.send(builder.build(), HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
    assertThat(response.statusCode()).as(response.body()).isEqualTo(expected);
    return objectMapper.readTree(response.body());
  }

  private HttpResponse<String> get(String path) throws Exception {
    HttpRequest request =
        HttpRequest.newBuilder(URI.create("http://localhost:" + port + path))
            .timeout(Duration.ofSeconds(15))
            .header("X-Demo-User", DevLiteSeed.DEMO_EMAIL)
            .GET()
            .build();
    return http.send(request, HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
  }
}
