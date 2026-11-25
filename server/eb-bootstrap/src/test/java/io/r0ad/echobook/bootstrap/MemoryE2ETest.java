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
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.test.context.ActiveProfiles;

/**
 * 记忆切片的真实 HTTP 验收：建书 → 讲述 → 抽取 → 待确认 → 确认/忽略 → 书级查询。
 * 抽取走确定性规则实现，保证可重复。
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@ActiveProfiles("test")
class MemoryE2ETest {

  @LocalServerPort private int port;

  @Autowired private ObjectMapper objectMapper;

  private final HttpClient http = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(5)).build();

  @Test
  void memoryTraversesExtractionConfirmationAndListing() throws Exception {
    JsonNode book = post("/api/v1/books", "{\"title\":\"我的一生\"}", 201, DevLiteSeed.DEMO_EMAIL);
    String bookId = book.at("/data/id").asText();

    JsonNode story = post(
        "/api/v1/books/" + bookId + "/stories",
        "{\"content\":\"小时候父亲带我去城南电影院看电影，那天下着小雨。母亲在家做饭。\",\"status\":\"done\"}",
        201,
        DevLiteSeed.DEMO_EMAIL);
    String storyId = story.at("/data/id").asText();

    JsonNode extracted = post(
        "/api/v1/stories/" + storyId + ":extract-memories", "", 200, DevLiteSeed.DEMO_EMAIL);
    List<String> values = values(extracted.at("/data"));
    assertThat(values).contains("父亲", "城南电影院");
    assertThat(extracted.at("/data").findValues("status"))
        .allSatisfy(node -> assertThat(node.asText()).isEqualTo("pending"));

    String placeId = idOf(extracted.at("/data"), "place", "城南电影院");
    String personId = idOf(extracted.at("/data"), "person", "父亲");

    JsonNode confirmed =
        post("/api/v1/memories/" + placeId + ":confirm", "", 200, DevLiteSeed.DEMO_EMAIL);
    assertThat(confirmed.at("/data/status").asText()).isEqualTo("confirmed");
    assertThat(confirmed.at("/data/quote").asText()).contains("城南电影院");

    JsonNode dismissed =
        post("/api/v1/memories/" + personId + ":dismiss", "", 200, DevLiteSeed.DEMO_EMAIL);
    assertThat(dismissed.at("/data/status").asText()).isEqualTo("dismissed");

    HttpResponse<String> confirmedOnly = get("/api/v1/books/" + bookId + "/memories?status=confirmed");
    assertThat(confirmedOnly.statusCode()).isEqualTo(200);
    JsonNode confirmedJson = objectMapper.readTree(confirmedOnly.body()).at("/data");
    assertThat(values(confirmedJson)).containsExactly("城南电影院");

    JsonNode defaultList =
        objectMapper.readTree(get("/api/v1/books/" + bookId + "/memories").body()).at("/data");
    assertThat(values(defaultList)).contains("城南电影院", "母亲").doesNotContain("父亲");
  }

  @Test
  void unknownUserCannotExtract() throws Exception {
    JsonNode book = post("/api/v1/books", "{\"title\":\"另一本\"}", 201, DevLiteSeed.DEMO_EMAIL);
    String bookId = book.at("/data/id").asText();
    JsonNode story = post(
        "/api/v1/books/" + bookId + "/stories",
        "{\"content\":\"父亲带我去城南电影院看电影，那天下着小雨。\",\"status\":\"done\"}",
        201,
        DevLiteSeed.DEMO_EMAIL);
    String storyId = story.at("/data/id").asText();

    JsonNode error = post(
        "/api/v1/stories/" + storyId + ":extract-memories",
        "",
        401,
        "nobody@echobook.local");
    assertThat(error.at("/code").asText()).isEqualTo("EB-40101");
  }

  private List<String> values(JsonNode array) {
    List<String> result = new ArrayList<>();
    array.forEach(node -> result.add(node.at("/value").asText()));
    return result;
  }

  private String idOf(JsonNode array, String type, String value) {
    for (JsonNode node : array) {
      if (node.at("/type").asText().equals(type) && node.at("/value").asText().equals(value)) {
        return node.at("/id").asText();
      }
    }
    throw new AssertionError("未找到记忆: " + type + "/" + value);
  }

  private JsonNode post(String path, String body, int expectedStatus, String user) throws Exception {
    HttpRequest request =
        HttpRequest.newBuilder(URI.create("http://localhost:" + port + path))
            .header("Content-Type", "application/json")
            .header("X-Demo-User", user)
            .POST(HttpRequest.BodyPublishers.ofString(body == null ? "" : body, StandardCharsets.UTF_8))
            .timeout(Duration.ofSeconds(15))
            .build();
    HttpResponse<String> response = http.send(request, HttpResponse.BodyHandlers.ofString());
    assertThat(response.statusCode())
        .as("POST %s -> %s", path, response.body())
        .isEqualTo(expectedStatus);
    return objectMapper.readTree(response.body());
  }

  private HttpResponse<String> get(String path) throws Exception {
    HttpRequest request =
        HttpRequest.newBuilder(URI.create("http://localhost:" + port + path))
            .header("X-Demo-User", DevLiteSeed.DEMO_EMAIL)
            .GET()
            .timeout(Duration.ofSeconds(15))
            .build();
    return http.send(request, HttpResponse.BodyHandlers.ofString());
  }
}
