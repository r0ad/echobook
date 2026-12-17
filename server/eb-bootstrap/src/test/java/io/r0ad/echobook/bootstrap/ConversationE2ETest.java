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
 * 3.1–4.1 的真实 HTTP 验收：随机端口启动，走完建书 → 讲述 → 开会话 → 追问 → 暂停 → 继续。
 * 生成器在无 key 时为 Stub，引用最近讲述的末尾片段。
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@ActiveProfiles("test")
class ConversationE2ETest {

  @LocalServerPort private int port;

  @Autowired private ObjectMapper objectMapper;

  private final HttpClient http = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(5)).build();

  @Test
  void conversationTraversesFullHttpPath() throws Exception {
    JsonNode book = post("/api/v1/books", "{\"title\":\"我的一生\",\"subtitle\":\"口述回忆录\"}", 201);
    String bookId = book.at("/data/id").asText();
    assertThat(bookId).isNotBlank();

    JsonNode story =
        post(
            "/api/v1/books/" + bookId + "/stories",
            "{\"content\":\"小时候最难忘的事，是跟着父亲去城南电影院\",\"status\":\"done\"}",
            201);
    assertThat(story.at("/data/wordCount").asInt()).isGreaterThanOrEqualTo(20);

    JsonNode conversation = post("/api/v1/books/" + bookId + "/conversations", "{}", 201);
    String conversationId = conversation.at("/data/id").asText();
    assertThat(conversation.at("/data/state").asText()).isEqualTo("idle");

    JsonNode turn =
        post(
            "/api/v1/conversations/" + conversationId + "/messages",
            "{\"content\":\"那年夏天\"}",
            201);
    String reply = turn.at("/data/reply/content").asText();
    String userTurn = turn.at("/data/userMessage/turnId").asText();
    String replyTurn = turn.at("/data/reply/turnId").asText();
    assertThat(reply).contains("城南电影院");
    assertThat(replyTurn).isEqualTo(userTurn);

    HttpResponse<String> detail = get("/api/v1/conversations/" + conversationId);
    assertThat(detail.statusCode()).isEqualTo(200);
    JsonNode detailJson = objectMapper.readTree(detail.body());
    assertThat(detailJson.at("/data/messages")).hasSize(2);
    assertThat(detailJson.at("/data/messages/1/role").asText()).isEqualTo("assistant");

    JsonNode paused = post("/api/v1/conversations/" + conversationId + ":pause", "", 200);
    assertThat(paused.at("/data/state").asText()).isEqualTo("paused");

    JsonNode resumed =
        post(
            "/api/v1/conversations/" + conversationId + "/messages",
            "{\"content\":\"后来呢\"}",
            201);
    assertThat(resumed.at("/data/reply/content").asText()).isNotBlank();
  }

  @Test
  void importsOnlySpeakerWordsAsDraftStoryAndRepeatedImportIsIdempotent() throws Exception {
    String bookId =
        post("/api/v1/books", "{\"title\":\"父亲的河岸\",\"subtitle\":\"口述回忆录\"}", 201)
            .at("/data/id")
            .asText();
    String conversationId =
        post("/api/v1/books/" + bookId + "/conversations", "{}", 201).at("/data/id").asText();
    String first = "我小时候和父亲住在河边，每天早上都能听见船笛声。";
    String second = "后来搬家时，我们把那只旧木箱也带走了。";

    post(
        "/api/v1/conversations/" + conversationId + "/messages",
        "{\"content\":\"" + first + "\"}",
        201);
    post(
        "/api/v1/conversations/" + conversationId + "/messages",
        "{\"content\":\"" + second + "\"}",
        201);

    JsonNode imported =
        post("/api/v1/conversations/" + conversationId + ":import-to-book", "", 200).at("/data");
    assertThat(imported).hasSize(1);
    String expected = first + "\n\n" + second;
    assertThat(imported.at("/0/content").asText()).isEqualTo(expected);
    assertThat(imported.at("/0/status").asText()).isEqualTo("draft");
    assertThat(imported.at("/0/wordCount").asInt()).isEqualTo(expected.length());
    String storyId = imported.at("/0/id").asText();

    JsonNode stories =
        objectMapper.readTree(get("/api/v1/books/" + bookId + "/stories").body()).at("/data");
    assertThat(stories).hasSize(1);
    assertThat(stories.at("/0/id").asText()).isEqualTo(storyId);
    assertThat(stories.at("/0/content").asText()).doesNotContain("城南电影院").isEqualTo(expected);

    JsonNode repeated =
        post("/api/v1/conversations/" + conversationId + ":import-to-book", "", 200).at("/data");
    assertThat(repeated).hasSize(1);
    assertThat(repeated.at("/0/id").asText()).isEqualTo(storyId);
    assertThat(objectMapper.readTree(get("/api/v1/books/" + bookId + "/stories").body()).at("/data"))
        .hasSize(1);
  }

  private JsonNode post(String path, String body, int expectedStatus) throws Exception {
    HttpRequest request =
        HttpRequest.newBuilder(URI.create("http://localhost:" + port + path))
            .header("Content-Type", "application/json")
            .header("X-Demo-User", DevLiteSeed.DEMO_EMAIL)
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
