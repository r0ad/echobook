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
  void manualRevisionAppendsVersionAndKeepsOldVersionQueryable() throws Exception {
    JsonNode book = post("/api/v1/books", "{\"title\":\"我的一生\"}", 201, DevLiteSeed.DEMO_EMAIL);
    String bookId = book.at("/data/id").asText();
    String storyId =
        post(
                "/api/v1/books/" + bookId + "/stories",
                "{\"content\":\"" + CONTENT + "\",\"status\":\"done\"}",
                201,
                DevLiteSeed.DEMO_EMAIL)
            .at("/data/id")
            .asText();

    JsonNode first =
        post(
                "/api/v1/stories/" + storyId + ":generate-draft",
                "",
                200,
                DevLiteSeed.DEMO_EMAIL)
            .at("/data");
    String firstDraftId = first.at("/id").asText();
    String originalTitle = first.at("/title").asText();

    String reviseBody =
        "{\"baseVersion\":1,\"title\":\"城南旧事（修订）\",\"paragraphs\":["
            + "{\"text\":\"我小时候，最难忘的是跟父亲去城南电影院。\","
            + "\"sourceQuote\":\"跟着父亲去城南电影院\"},"
            + "{\"text\":\"那天下着小雨，我们提前到了。\","
            + "\"sourceQuote\":\"那天下着小雨，我们提前到了。\"}]}";
    JsonNode second =
        post(
                "/api/v1/books/" + bookId + "/drafts/" + firstDraftId + ":revise",
                reviseBody,
                200,
                DevLiteSeed.DEMO_EMAIL)
            .at("/data");
    String secondDraftId = second.at("/id").asText();
    assertThat(secondDraftId).isNotEqualTo(firstDraftId);
    assertThat(second.at("/version").asInt()).isEqualTo(2);
    assertThat(second.at("/title").asText()).isEqualTo("城南旧事（修订）");
    assertThat(second.at("/paragraphs").size()).isEqualTo(2);
    assertThat(second.at("/paragraphs/0/text").asText())
        .isEqualTo("我小时候，最难忘的是跟父亲去城南电影院。[待确认]");
    assertThat(second.at("/paragraphs/0/needsConfirmation").asBoolean()).isTrue();
    assertThat(second.at("/paragraphs/0/sourceQuote").asText())
        .isEqualTo("跟着父亲去城南电影院");

    HttpResponse<String> old = get("/api/v1/drafts/" + firstDraftId);
    assertThat(old.statusCode()).isEqualTo(200);
    JsonNode oldData = objectMapper.readTree(old.body()).at("/data");
    assertThat(oldData.at("/version").asInt()).isEqualTo(1);
    assertThat(oldData.at("/title").asText()).isEqualTo(originalTitle);
    assertThat(oldData.at("/paragraphs/0/text").asText())
        .isNotEqualTo("我小时候，最难忘的是跟父亲去城南电影院。[待确认]");

    HttpResponse<String> revised = get("/api/v1/drafts/" + secondDraftId);
    assertThat(revised.statusCode()).isEqualTo(200);
    assertThat(objectMapper.readTree(revised.body()).at("/data/version").asInt()).isEqualTo(2);

    JsonNode versions =
        objectMapper.readTree(get("/api/v1/stories/" + storyId + "/drafts").body()).at("/data");
    assertThat(versions.size()).isEqualTo(2);
    assertThat(versions.get(0).at("/version").asInt()).isEqualTo(2);
    assertThat(versions.get(0).at("/title").asText()).isEqualTo("城南旧事（修订）");
    assertThat(versions.get(1).at("/version").asInt()).isEqualTo(1);
    assertThat(versions.get(1).at("/title").asText()).isEqualTo(originalTitle);

    JsonNode conflict =
        post(
            "/api/v1/books/" + bookId + "/drafts/" + firstDraftId + ":revise",
            reviseBody,
            409,
            DevLiteSeed.DEMO_EMAIL);
    assertThat(conflict.at("/code").asText()).isEqualTo("EB-40902");
    assertThat(
            objectMapper.readTree(get("/api/v1/stories/" + storyId + "/drafts").body()).at("/data").size())
        .isEqualTo(2);
  }

  @Test
  void unknownUserCannotGenerate() throws Exception {
    JsonNode response =
        post("/api/v1/stories/any:generate-draft", "", 401, "nobody@echobook.local");
    assertThat(response.at("/code").asText()).isEqualTo("EB-40101");
  }

  @Test
  void nonMemberWithMalformedFinalAndReviseBodiesGetsNotFoundInsteadOfValidationError()
      throws Exception {
    JsonNode book = post("/api/v1/books", "{\"title\":\"权限顺序\"}", 201, DevLiteSeed.DEMO_EMAIL);
    String bookId = book.at("/data/id").asText();
    String storyId =
        post(
                "/api/v1/books/" + bookId + "/stories",
                "{\"content\":\"" + CONTENT + "\",\"status\":\"done\"}",
                201,
                DevLiteSeed.DEMO_EMAIL)
            .at("/data/id")
            .asText();
    String draftId =
        post(
                "/api/v1/stories/" + storyId + ":generate-draft",
                "",
                200,
                DevLiteSeed.DEMO_EMAIL)
            .at("/data/id")
            .asText();

    JsonNode outsider =
        objectMapper.readTree(
            send(
                    "POST",
                    "/api/v1/auth/register",
                    "{\"email\":\"outsider-"
                        + System.nanoTime()
                        + "@example.com\",\"password\":\"password123\",\"displayName\":\"外人\"}",
                    null)
                .body());
    String outsiderToken = outsider.at("/data/token").asText();

    HttpResponse<String> finalAsOutsider =
        send(
            "PUT",
            "/api/v1/books/" + bookId + "/stories/" + storyId + "/final",
            "{\"source\":\"NOT_A_SOURCE\",\"draftId\":\"foreign-draft\"}",
            outsiderToken);
    assertThat(finalAsOutsider.statusCode()).as(finalAsOutsider.body()).isEqualTo(404);
    assertThat(objectMapper.readTree(finalAsOutsider.body()).at("/code").asText())
        .isEqualTo("EB-40401");

    HttpResponse<String> reviseAsOutsider =
        send(
            "POST",
            "/api/v1/books/" + bookId + "/drafts/" + draftId + ":revise",
            "{\"title\":\"越权修改\"}",
            outsiderToken);
    assertThat(reviseAsOutsider.statusCode()).as(reviseAsOutsider.body()).isEqualTo(404);
    assertThat(objectMapper.readTree(reviseAsOutsider.body()).at("/code").asText())
        .isEqualTo("EB-40401");

    JsonNode demoLogin =
        objectMapper.readTree(
            send(
                    "POST",
                    "/api/v1/auth/login",
                    "{\"email\":\"demo@echobook.local\",\"password\":\"demo1234\"}",
                    null)
                .body());
    String demoToken = demoLogin.at("/data/token").asText();
    HttpResponse<String> finalAsMember =
        send(
            "PUT",
            "/api/v1/books/" + bookId + "/stories/" + storyId + "/final",
            "{\"source\":\"NOT_A_SOURCE\",\"draftId\":\"foreign-draft\"}",
            demoToken);
    assertThat(finalAsMember.statusCode()).as(finalAsMember.body()).isEqualTo(400);
    assertThat(objectMapper.readTree(finalAsMember.body()).at("/code").asText())
        .isEqualTo("EB-40001");
    JsonNode reviseAsMember =
        post(
            "/api/v1/books/" + bookId + "/drafts/" + draftId + ":revise",
            "{\"title\":\"缺少基准版本\"}",
            400,
            DevLiteSeed.DEMO_EMAIL);
    assertThat(reviseAsMember.at("/code").asText()).isEqualTo("EB-40001");
  }

  private HttpResponse<String> send(String method, String path, String body, String bearer)
      throws Exception {
    HttpRequest.Builder builder =
        HttpRequest.newBuilder(URI.create("http://localhost:" + port + path))
            .timeout(Duration.ofSeconds(15))
            .header("Content-Type", "application/json")
            .method(
                method,
                body == null || body.isEmpty()
                    ? HttpRequest.BodyPublishers.noBody()
                    : HttpRequest.BodyPublishers.ofString(body, StandardCharsets.UTF_8));
    if (bearer != null) {
      builder.header("Authorization", "Bearer " + bearer);
    }
    return http.send(builder.build(), HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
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
