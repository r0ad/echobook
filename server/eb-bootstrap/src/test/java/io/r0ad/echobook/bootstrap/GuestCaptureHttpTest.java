package io.r0ad.echobook.bootstrap;

import static org.assertj.core.api.Assertions.assertThat;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.sql.Timestamp;
import java.time.Duration;
import java.time.Instant;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.test.context.ActiveProfiles;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

@SpringBootTest(
    webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT,
    properties = "echobook.auth.demo-header-enabled=false")
@ActiveProfiles("test")
class GuestCaptureHttpTest {

  @LocalServerPort private int port;
  @Autowired private ObjectMapper json;
  @Autowired private JdbcClient jdbc;
  private final HttpClient http =
      HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(5)).build();

  @Test
  void ownerSharesLinkAndAnonymousVisitorAddsReadableDraft() throws Exception {
    String owner = register("owner");
    String stranger = register("stranger");
    JsonNode createdBook = post("/api/v1/books", "{\"title\":\"外公的船坞\"}", 201, owner);
    String bookId = createdBook.at("/data/id").asText();

    HttpResponse<String> anonymousCreate =
        send("POST", "/api/v1/books/" + bookId + "/capture-invites", "", null);
    assertThat(anonymousCreate.statusCode()).isEqualTo(401);

    HttpResponse<String> unknown =
        send("GET", "/api/v1/public/capture-invites/not-a-real-token", null, null);
    assertThat(unknown.statusCode()).isEqualTo(404);
    JsonNode unknownBody = json.readTree(unknown.body());
    assertThat(unknownBody.at("/code").asText()).isEqualTo("EB-40401");
    assertThat(unknownBody.at("/message").asText()).isEqualTo("讲述邀请不存在或已失效");

    String strangerId = json.readTree(
        send("GET", "/api/v1/auth/me", null, stranger).body()).at("/data/id").asText();
    jdbc.sql("""
            INSERT INTO eb_book_member (book_id, user_id, role, created_at)
            VALUES (:book, :user, 'COLLABORATOR', :now)
            """)
        .param("book", bookId).param("user", strangerId)
        .param("now", Timestamp.from(Instant.now())).update();
    HttpResponse<String> memberCreate =
        send("POST", "/api/v1/books/" + bookId + "/capture-invites", "", stranger);
    assertThat(memberCreate.statusCode()).isEqualTo(403);
    assertThat(json.readTree(memberCreate.body()).at("/code").asText()).isEqualTo("EB-40301");

    JsonNode invite = post(
        "/api/v1/books/" + bookId + "/capture-invites", "", 201, owner).at("/data");
    String token = invite.at("/token").asText();
    assertThat(token).hasSize(43);
    assertThat(invite.at("/bookId").asText()).isEqualTo(bookId);
    assertThat(invite.at("/expiresAt").asText()).isNotBlank();
    String storedHash = jdbc.sql(
            "SELECT token_hash FROM eb_guest_capture_invite WHERE book_id = :book")
        .param("book", bookId).query(String.class).single();
    assertThat(storedHash).hasSize(64).isNotEqualTo(token);

    HttpResponse<String> infoResponse =
        send("GET", "/api/v1/public/capture-invites/" + token, null, null);
    assertThat(infoResponse.statusCode()).isEqualTo(200);
    JsonNode info = json.readTree(infoResponse.body()).at("/data");
    assertThat(info.at("/bookTitle").asText()).isEqualTo("外公的船坞");
    assertThat(info.at("/expiresAt").asText()).isNotBlank();
    assertThat(info.propertyNames()).containsExactlyInAnyOrder("bookTitle", "expiresAt");

    String text = "外公年轻时在江边修了一辈子木船，总说木头也有自己的脾气。";
    HttpResponse<String> submitted = send(
        "POST", "/api/v1/public/capture-invites/" + token + "/stories",
        "{\"content\":\"" + text + "\"}", null);
    assertThat(submitted.statusCode()).as(submitted.body()).isEqualTo(201);
    JsonNode receipt = json.readTree(submitted.body()).at("/data");
    assertThat(receipt.propertyNames()).containsExactlyInAnyOrder("id", "wordCount", "createdAt");
    assertThat(receipt.at("/wordCount").asInt()).isEqualTo(text.length());
    String storyId = receipt.at("/id").asText();
    assertThat(submitted.body()).doesNotContain("authorId", token);

    JsonNode stories = get("/api/v1/books/" + bookId + "/stories", owner).at("/data");
    assertThat(stories.findValuesAsString("id")).contains(storyId);

    HttpResponse<String> shortBody = send(
        "POST", "/api/v1/public/capture-invites/" + token + "/stories",
        "{\"content\":\"太短\"}", null);
    assertThat(shortBody.statusCode()).isEqualTo(400);
    assertThat(json.readTree(shortBody.body()).at("/code").asText()).isEqualTo("EB-40002");
    HttpResponse<String> invalidSubmit = send(
        "POST", "/api/v1/public/capture-invites/" + token + "x/stories",
        "{\"content\":\"" + text + "\"}", null);
    assertThat(invalidSubmit.statusCode()).isEqualTo(404);
    assertThat(jdbc.sql("SELECT COUNT(*) FROM eb_story WHERE book_id = :book")
        .param("book", bookId).query(Integer.class).single()).isEqualTo(1);
  }

  private String register(String prefix) throws Exception {
    String email = prefix + "-" + System.nanoTime() + "@example.com";
    return post("/api/v1/auth/register",
        "{\"email\":\"" + email + "\",\"password\":\"password123\",\"displayName\":\"测试家人\"}",
        201, null).at("/data/token").asText();
  }

  private JsonNode post(String path, String body, int expected, String token) throws Exception {
    HttpResponse<String> response = send("POST", path, body, token);
    assertThat(response.statusCode()).as(response.body()).isEqualTo(expected);
    return json.readTree(response.body());
  }

  private JsonNode get(String path, String token) throws Exception {
    HttpResponse<String> response = send("GET", path, null, token);
    assertThat(response.statusCode()).as(response.body()).isEqualTo(200);
    return json.readTree(response.body());
  }

  private HttpResponse<String> send(String method, String path, String body, String token)
      throws Exception {
    HttpRequest.Builder builder = HttpRequest.newBuilder(URI.create("http://127.0.0.1:" + port + path))
        .timeout(Duration.ofSeconds(10))
        .header("Content-Type", "application/json");
    if (token != null) builder.header("Authorization", "Bearer " + token);
    if ("GET".equals(method)) {
      builder.GET();
    } else {
      builder.POST(HttpRequest.BodyPublishers.ofString(body == null ? "" : body));
    }
    return http.send(builder.build(), HttpResponse.BodyHandlers.ofString());
  }
}
