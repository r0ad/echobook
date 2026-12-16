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

/** 真实鉴权路径：关掉测试兼容头，全部走注册/登录拿到的 Bearer。 */
@SpringBootTest(
    webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT,
    properties = "echobook.auth.demo-header-enabled=false")
@ActiveProfiles("test")
class AuthE2ETest {

  @LocalServerPort private int port;

  @Autowired private ObjectMapper objectMapper;

  private final HttpClient http =
      HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(5)).build();

  @Test
  void registerLoginAndAccessProtectedResource() throws Exception {
    JsonNode registered = post("/api/v1/auth/register",
        "{\"email\":\"alice@example.com\",\"password\":\"password123\",\"displayName\":\"Alice\"}",
        201, null);
    String token = registered.at("/data/token").asText();
    assertThat(token).isNotBlank();
    assertThat(registered.toString()).doesNotContain("password");

    JsonNode me = get("/api/v1/auth/me", token, 200);
    assertThat(me.at("/data/email").asText()).isEqualTo("alice@example.com");

    JsonNode book = post("/api/v1/books", "{\"title\":\"Alice 的书\"}", 201, token);
    assertThat(book.at("/data/title").asText()).isEqualTo("Alice 的书");

    JsonNode login = post("/api/v1/auth/login",
        "{\"email\":\"ALICE@example.com\",\"password\":\"password123\"}", 200, null);
    assertThat(login.at("/data/token").asText()).isNotBlank();

    assertThat(post("/api/v1/auth/logout", "", 204, token)).isNotNull();
  }

  @Test
  void forgedDemoHeaderIsIgnoredAndMissingTokenRejected() throws Exception {
    HttpResponse<String> forged = postRaw("/api/v1/books", "{\"title\":\"伪造\"}", null,
        "X-Demo-User", DevLiteSeed.DEMO_EMAIL);
    assertThat(forged.statusCode()).isEqualTo(401);
    assertThat(objectMapper.readTree(forged.body()).at("/code").asText()).isEqualTo("EB-40102");

    HttpResponse<String> missing = getRaw("/api/v1/books", null);
    assertThat(missing.statusCode()).isEqualTo(401);
  }

  @Test
  void booksAreIsolatedBetweenUsers() throws Exception {
    JsonNode a = post("/api/v1/auth/register",
        "{\"email\":\"a-" + System.nanoTime() + "@example.com\",\"password\":\"password123\",\"displayName\":\"A\"}",
        201, null);
    JsonNode b = post("/api/v1/auth/register",
        "{\"email\":\"b-" + System.nanoTime() + "@example.com\",\"password\":\"password123\",\"displayName\":\"B\"}",
        201, null);

    JsonNode book = post("/api/v1/books", "{\"title\":\"A 的私人书\"}", 201, a.at("/data/token").asText());
    String bookId = book.at("/data/id").asText();

    HttpResponse<String> forbidden = getRaw("/api/v1/books/" + bookId, b.at("/data/token").asText());
    assertThat(forbidden.statusCode()).isEqualTo(404);
    assertThat(objectMapper.readTree(forbidden.body()).at("/code").asText()).isEqualTo("EB-40401");
  }

  @Test
  void demoAccountCanLoginAndSeeSeedBook() throws Exception {
    JsonNode login = post("/api/v1/auth/login",
        "{\"email\":\"demo@echobook.local\",\"password\":\"demo1234\"}", 200, null);
    String token = login.at("/data/token").asText();

    JsonNode books = get("/api/v1/books", token, 200).at("/data");
    assertThat(books.findValuesAsString("title")).contains("我的一生");
  }

  @Test
  void securityAuditListsOnlyOwnLoginHistoryAndNeverReturnsCredentials() throws Exception {
    String suffix = Long.toString(System.nanoTime());
    String email = "audit-" + suffix + "@example.com";
    String otherEmail = "other-" + suffix + "@example.com";
    JsonNode victim = post(
        "/api/v1/auth/register",
        "{\"email\":\"" + email + "\",\"password\":\"password123\",\"displayName\":\"Audit\"}",
        201,
        null);
    String victimToken = victim.at("/data/token").asText();
    String victimId = victim.at("/data/user/id").asText();
    JsonNode other = post(
        "/api/v1/auth/register",
        "{\"email\":\"" + otherEmail + "\",\"password\":\"password123\",\"displayName\":\"Other\"}",
        201,
        null);
    String otherToken = other.at("/data/token").asText();

    post(
        "/api/v1/auth/login",
        "{\"email\":\"AUDIT-" + suffix + "@example.com\",\"password\":\"password123\"}",
        200,
        null);
    post(
        "/api/v1/auth/login",
        "{\"email\":\"" + email + "\",\"password\":\"wrong-password\"}",
        401,
        null);

    HttpResponse<String> raw = getRaw("/api/v1/audit-logs?limit=10", victimToken);
    assertThat(raw.statusCode()).isEqualTo(200);
    JsonNode logs = objectMapper.readTree(raw.body()).at("/data");
    assertThat(logs.size()).isEqualTo(2);
    assertThat(logs.findValuesAsString("action"))
        .containsExactly("auth.login_failed", "auth.login_succeeded");
    assertThat(logs.findValuesAsString("target")).allMatch(("user:" + victimId)::equals);
    assertThat(logs.get(0).at("/detail/reason").asText()).isEqualTo("invalid_credentials");
    assertThat(raw.body())
        .doesNotContain(email, otherEmail, "password123", "wrong-password", "127.0.0.1")
        .doesNotContain("userAgent", "user-agent", "\"ip\"", "actorId");

    HttpResponse<String> otherLogs = getRaw("/api/v1/audit-logs", otherToken);
    assertThat(otherLogs.statusCode()).isEqualTo(200);
    assertThat(objectMapper.readTree(otherLogs.body()).at("/data").size()).isZero();

    assertThat(getRaw("/api/v1/audit-logs", null).statusCode()).isEqualTo(401);
  }

  private JsonNode post(String path, String body, int expected, String token) throws Exception {
    HttpResponse<String> response = postRaw(path, body, token, null, null);
    assertThat(response.statusCode()).as(response.body()).isEqualTo(expected);
    return response.body().isBlank() ? objectMapper.nullNode() : objectMapper.readTree(response.body());
  }

  private JsonNode get(String path, String token, int expected) throws Exception {
    HttpResponse<String> response = getRaw(path, token);
    assertThat(response.statusCode()).as(response.body()).isEqualTo(expected);
    return objectMapper.readTree(response.body());
  }

  private HttpResponse<String> postRaw(
      String path, String body, String token, String headerName, String headerValue)
      throws Exception {
    HttpRequest.Builder builder = HttpRequest.newBuilder(URI.create(base() + path))
        .timeout(Duration.ofSeconds(10))
        .header("Content-Type", "application/json")
        .POST(HttpRequest.BodyPublishers.ofString(body, StandardCharsets.UTF_8));
    if (token != null) {
      builder.header("Authorization", "Bearer " + token);
    }
    if (headerName != null) {
      builder.header(headerName, headerValue);
    }
    return http.send(builder.build(), HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
  }

  private HttpResponse<String> getRaw(String path, String token) throws Exception {
    HttpRequest.Builder builder = HttpRequest.newBuilder(URI.create(base() + path))
        .timeout(Duration.ofSeconds(10))
        .GET();
    if (token != null) {
      builder.header("Authorization", "Bearer " + token);
    }
    return http.send(builder.build(), HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
  }

  private String base() {
    return "http://127.0.0.1:" + port;
  }
}
