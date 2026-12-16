package io.r0ad.echobook.bootstrap;

import static org.assertj.core.api.Assertions.assertThat;

import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;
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
 * 目录切片的真实 HTTP 验收：建书 → 多主题讲述 → 生成 v1 → 章节与缺口 → 再生成 v2 → 旧版可读。
 * 归类走确定性关键词，保证可重复。
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@ActiveProfiles("test")
class OutlineE2ETest {

  private static final String CHILDHOOD =
      "小时候，我跟着玩伴在田埂上放过牛，还在河边捉过鱼，那是我最快乐的时光。";
  private static final String CAREER =
      "进厂当了工人，跟着师傅学车床，一干就是十年，后来还带过两个徒弟。";
  private static final String UNSORTED = "今天天气不错，出门走了走，心情也好了不少。";

  @LocalServerPort private int port;

  @Autowired private ObjectMapper objectMapper;

  private final HttpClient http =
      HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(5)).build();

  @Test
  void outlineTraversesThemesGapsAndVersions() throws Exception {
    JsonNode book = post("/api/v1/books", "{\"title\":\"我的一生\"}", 201, DevLiteSeed.DEMO_EMAIL);
    String bookId = book.at("/data/id").asText();
    story(bookId, CHILDHOOD);
    story(bookId, CAREER);
    story(bookId, UNSORTED);

    JsonNode first =
        post("/api/v1/books/" + bookId + "/outline:generate", "", 200, DevLiteSeed.DEMO_EMAIL);
    JsonNode data = first.at("/data");
    assertThat(data.at("/version").asInt()).isEqualTo(1);
    assertThat(data.at("/totalStories").asInt()).isEqualTo(2);
    assertThat(data.at("/chapters")).hasSize(2);
    assertThat(data.at("/chapters/0/theme").asText()).isEqualTo("childhood");
    assertThat(data.at("/chapters/0/title").asText()).isEqualTo("童年");
    assertThat(data.at("/chapters/1/theme").asText()).isEqualTo("career");
    assertThat(data.at("/gaps")).hasSize(10);

    JsonNode second =
        post("/api/v1/books/" + bookId + "/outline:generate", "", 200, DevLiteSeed.DEMO_EMAIL);
    assertThat(second.at("/data/version").asInt()).isEqualTo(2);

    HttpResponse<String> old =
        get("/api/v1/books/" + bookId + "/outline?version=1", DevLiteSeed.DEMO_EMAIL);
    assertThat(old.statusCode()).isEqualTo(200);
    assertThat(objectMapper.readTree(old.body()).at("/data/version").asInt()).isEqualTo(1);

    HttpResponse<String> latest = get("/api/v1/books/" + bookId + "/outline", DevLiteSeed.DEMO_EMAIL);
    assertThat(latest.statusCode()).isEqualTo(200);
    assertThat(objectMapper.readTree(latest.body()).at("/data/version").asInt()).isEqualTo(2);
  }

  @Test
  void membersCanReassignAndReorderStoriesWithoutRewritingOldVersions() throws Exception {
    JsonNode book = post("/api/v1/books", "{\"title\":\"可以重新编排的回忆\"}", 201, DevLiteSeed.DEMO_EMAIL);
    String bookId = book.at("/data/id").asText();
    String firstChildhood = story(bookId, CHILDHOOD);
    String secondChildhood = story(bookId, "小时候，我和姐姐在村口的小河边捉鱼，总舍不得回家。");
    String career = story(bookId, CAREER);

    JsonNode generated =
        post("/api/v1/books/" + bookId + "/outline:generate", "", 200, DevLiteSeed.DEMO_EMAIL).at("/data");
    assertThat(generated.at("/version").asInt()).isEqualTo(1);
    assertThat(generated.at("/chapters/0/stories/0/id").asText()).isEqualTo(firstChildhood);
    assertThat(generated.at("/chapters/0/stories/1/id").asText()).isEqualTo(secondChildhood);

    String path = "/api/v1/books/" + bookId + "/outline";
    String revisedPayload = """
        {"baseVersion":1,"chapters":[
          {"theme":"career","title":"我的工厂岁月","storyIds":["%s","%s"]},
          {"theme":"childhood","title":"田埂上的童年","storyIds":["%s"]}
        ]}
        """.formatted(secondChildhood, career, firstChildhood);
    HttpResponse<String> response = put(path, revisedPayload, DevLiteSeed.DEMO_EMAIL);
    assertThat(response.statusCode()).as(response.body()).isEqualTo(200);
    JsonNode revised = objectMapper.readTree(response.body()).at("/data");
    assertThat(revised.at("/version").asInt()).isEqualTo(2);
    assertThat(revised.at("/chapters/0/title").asText()).isEqualTo("我的工厂岁月");
    assertThat(revised.at("/chapters/0/stories/0/id").asText()).isEqualTo(secondChildhood);
    assertThat(revised.at("/chapters/0/stories/1/id").asText()).isEqualTo(career);
    assertThat(revised.at("/chapters/1/title").asText()).isEqualTo("田埂上的童年");
    assertThat(revised.at("/chapters/1/stories")).hasSize(1);
    assertThat(revised.at("/chapters/1/stories/0/id").asText()).isEqualTo(firstChildhood);
    assertThat(revised.at("/totalStories").asInt()).isEqualTo(3);

    HttpResponse<String> old = get(path + "?version=1", DevLiteSeed.DEMO_EMAIL);
    JsonNode oldView = objectMapper.readTree(old.body()).at("/data");
    assertThat(oldView.at("/chapters/0/theme").asText()).isEqualTo("childhood");
    assertThat(oldView.at("/chapters/0/stories/0/id").asText()).isEqualTo(firstChildhood);
    assertThat(oldView.at("/chapters/0/stories/1/id").asText()).isEqualTo(secondChildhood);
    assertThat(oldView.at("/chapters/1/stories/0/id").asText()).isEqualTo(career);

    HttpResponse<String> stale = put(path, revisedPayload, DevLiteSeed.DEMO_EMAIL);
    assertThat(stale.statusCode()).isEqualTo(409);
    assertThat(objectMapper.readTree(stale.body()).at("/code").asText()).isEqualTo("EB-40904");

    String duplicatePayload = """
        {"baseVersion":2,"chapters":[
          {"theme":"career","title":"我的工厂岁月","storyIds":["%s"]},
          {"theme":"childhood","title":"田埂上的童年","storyIds":["%s"]}
        ]}
        """.formatted(firstChildhood, firstChildhood);
    HttpResponse<String> invalid = put(path, duplicatePayload, DevLiteSeed.DEMO_EMAIL);
    assertThat(invalid.statusCode()).isEqualTo(400);
    assertThat(objectMapper.readTree(invalid.body()).at("/code").asText()).isEqualTo("EB-40001");

    HttpResponse<String> stillLatest = get(path, DevLiteSeed.DEMO_EMAIL);
    JsonNode latest = objectMapper.readTree(stillLatest.body()).at("/data");
    assertThat(latest.at("/version").asInt()).isEqualTo(2);
    assertThat(latest.at("/chapters/0/stories/0/id").asText()).isEqualTo(secondChildhood);
    assertThat(latest.at("/chapters/1/stories/0/id").asText()).isEqualTo(firstChildhood);
  }

  @Test
  void unknownUserCannotGenerate() throws Exception {
    JsonNode response =
        post("/api/v1/books/any/outline:generate", "", 401, "nobody@echobook.local");
    assertThat(response.at("/code").asText()).isEqualTo("EB-40101");
  }

  private String story(String bookId, String content) throws Exception {
    return post(
        "/api/v1/books/" + bookId + "/stories",
        "{\"content\":\"" + content + "\",\"status\":\"done\"}",
        201,
        DevLiteSeed.DEMO_EMAIL).at("/data/id").asText();
  }

  private HttpResponse<String> put(String path, String body, String email) throws Exception {
    HttpRequest request =
        HttpRequest.newBuilder(URI.create("http://localhost:" + port + path))
            .timeout(Duration.ofSeconds(15))
            .header("Content-Type", "application/json")
            .header("X-Demo-User", email)
            .PUT(HttpRequest.BodyPublishers.ofString(body, StandardCharsets.UTF_8))
            .build();
    return http.send(request, HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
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

  private HttpResponse<String> get(String path, String email) throws Exception {
    HttpRequest request =
        HttpRequest.newBuilder(URI.create("http://localhost:" + port + path))
            .timeout(Duration.ofSeconds(15))
            .header("X-Demo-User", email)
            .GET()
            .build();
    return http.send(request, HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
  }
}
