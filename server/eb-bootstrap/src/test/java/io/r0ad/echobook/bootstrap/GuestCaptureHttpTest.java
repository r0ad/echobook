package io.r0ad.echobook.bootstrap;

import static org.assertj.core.api.Assertions.assertThat;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.sql.Timestamp;
import java.time.Duration;
import java.time.Instant;
import java.util.HexFormat;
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

  @Test
  void ownerListsAndRevokesInvitesWithoutExposingSecretsOrBreakingOtherInvites() throws Exception {
    String owner = register("list-owner");
    String member = register("list-member");
    String stranger = register("list-stranger");
    String anotherOwner = register("list-another-owner");
    String bookId = post("/api/v1/books", "{\"title\":\"奶奶的菜园\"}", 201, owner)
        .at("/data/id").asText();
    String anotherBook = post("/api/v1/books", "{\"title\":\"另一家的菜园\"}", 201, anotherOwner)
        .at("/data/id").asText();
    String memberId = get("/api/v1/auth/me", member).at("/data/id").asText();
    jdbc.sql("""
            INSERT INTO eb_book_member (book_id, user_id, role, created_at)
            VALUES (:book, :user, 'COLLABORATOR', :now)
            """)
        .param("book", bookId).param("user", memberId)
        .param("now", Timestamp.from(Instant.now())).update();
    String base = "/api/v1/books/" + bookId + "/capture-invites";
    JsonNode createdA = post(base, "", 201, owner).at("/data");
    JsonNode createdB = post(base, "", 201, owner).at("/data");
    String tokenA = createdA.at("/token").asText();
    String tokenB = createdB.at("/token").asText();
    String inviteA = inviteIdFor(tokenA);
    String inviteB = inviteIdFor(tokenB);
    assertThat(createdA.at("/id").asText()).isEqualTo(inviteA);
    assertThat(createdB.at("/id").asText()).isEqualTo(inviteB);

    assertThat(send("GET", base, null, null).statusCode()).isEqualTo(401);
    assertThat(send("DELETE", base + "/" + inviteA, null, null).statusCode()).isEqualTo(401);
    assertError(send("GET", base, null, member), 403, "EB-40301");
    assertError(send("GET", base, null, stranger), 404, "EB-40401");
    assertError(send("GET", "/api/v1/books/" + anotherBook + "/capture-invites", null, owner),
        404, "EB-40401");
    assertError(send("DELETE", base + "/" + inviteA, null, member), 403, "EB-40301");
    assertError(send("DELETE", base + "/" + inviteA, null, stranger), 404, "EB-40401");
    assertError(send("DELETE", "/api/v1/books/" + anotherBook + "/capture-invites/" + inviteA,
        null, anotherOwner), 404, "EB-40401");

    HttpResponse<String> listed = send("GET", base, null, owner);
    assertThat(listed.statusCode()).as(listed.body()).isEqualTo(200);
    assertThat(listed.body()).doesNotContain(tokenA, tokenB, "tokenHash", "token_hash");
    JsonNode items = json.readTree(listed.body()).at("/data/items");
    assertThat(items.findValuesAsString("id")).containsExactlyInAnyOrder(inviteA, inviteB);
    assertThat(items).allSatisfy(item -> {
      assertThat(item.propertyNames()).containsExactlyInAnyOrder("id", "createdAt", "expiresAt");
      assertThat(item.at("/createdAt").asText()).isNotBlank();
      assertThat(item.at("/expiresAt").asText()).isNotBlank();
    });

    String arrivedBeforeRevoke = "奶奶总在清晨给番茄浇水，说叶子上的露水要趁早收。";
    HttpResponse<String> accepted = send("POST", "/api/v1/public/capture-invites/" + tokenA + "/stories",
        "{\"content\":\"" + arrivedBeforeRevoke + "\"}", null);
    assertThat(accepted.statusCode()).as(accepted.body()).isEqualTo(201);
    String storyId = json.readTree(accepted.body()).at("/data/id").asText();

    HttpResponse<String> revoked = send("DELETE", base + "/" + inviteA, null, owner);
    assertThat(revoked.statusCode()).as(revoked.body()).isEqualTo(204);
    assertThat(revoked.body()).isEmpty();
    assertError(send("GET", "/api/v1/public/capture-invites/" + tokenA, null, null),
        404, "EB-40401");
    assertError(send("POST", "/api/v1/public/capture-invites/" + tokenA + "/stories",
        "{\"content\":\"撤销后不能再收到的讲述内容，需要至少二十个字。\"}", null),
        404, "EB-40401");
    assertError(send("DELETE", base + "/" + inviteA, null, owner), 404, "EB-40401");
    assertThat(send("GET", "/api/v1/public/capture-invites/" + tokenB, null, null).statusCode())
        .isEqualTo(200);

    HttpResponse<String> remaining = send("GET", base, null, owner);
    assertThat(remaining.statusCode()).isEqualTo(200);
    assertThat(json.readTree(remaining.body()).at("/data/items").findValuesAsString("id"))
        .containsExactly(inviteB);
    assertThat(get("/api/v1/books/" + bookId + "/stories", owner).at("/data").findValuesAsString("id"))
        .contains(storyId);
    assertThat(jdbc.sql("SELECT COUNT(*) FROM eb_story WHERE book_id = :book")
        .param("book", bookId).query(Integer.class).single()).isEqualTo(1);
  }

  private String inviteIdFor(String token) throws Exception {
    String digest = HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256")
        .digest(token.getBytes(StandardCharsets.UTF_8)));
    return jdbc.sql("SELECT id FROM eb_guest_capture_invite WHERE token_hash = :digest")
        .param("digest", digest).query(String.class).single();
  }

  private void assertError(HttpResponse<String> response, int status, String code) throws Exception {
    assertThat(response.statusCode()).as(response.body()).isEqualTo(status);
    assertThat(json.readTree(response.body()).at("/code").asText()).isEqualTo(code);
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
    } else if ("DELETE".equals(method)) {
      builder.DELETE();
    } else {
      builder.POST(HttpRequest.BodyPublishers.ofString(body == null ? "" : body));
    }
    return http.send(builder.build(), HttpResponse.BodyHandlers.ofString());
  }
}
