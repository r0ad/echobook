package io.r0ad.echobook.bootstrap;

import static org.assertj.core.api.Assertions.assertThat;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.test.context.ActiveProfiles;
import tools.jackson.databind.ObjectMapper;

/** 真实过滤器链：公开短链端点免登录可到达，管理端点仍要求 Bearer。 */
@SpringBootTest(
    webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT,
    properties = "echobook.auth.demo-header-enabled=false")
@ActiveProfiles("test")
class SharePublicRouteE2ETest {

  @LocalServerPort private int port;
  @Autowired private JdbcClient jdbc;
  @Autowired private ObjectMapper json;
  private final HttpClient http =
      HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(5)).build();

  @Test
  void unknownShareTokenReachesPublicControllerWithoutAuthentication() throws Exception {
    HttpResponse<String> response = http.send(
        HttpRequest.newBuilder(URI.create("http://127.0.0.1:" + port + "/s/no-such-token"))
            .timeout(Duration.ofSeconds(5)).GET().build(),
        HttpResponse.BodyHandlers.ofString());

    assertThat(response.statusCode()).isEqualTo(404);
    assertThat(response.headers().firstValue("content-type").orElse(""))
        .startsWith("text/html").containsIgnoringCase("utf-8");
    assertThat(response.body()).contains("这份分享已失效");
  }

  @Test
  void shareManagementStillRequiresAuthentication() throws Exception {
    HttpResponse<String> response = http.send(
        HttpRequest.newBuilder(URI.create("http://127.0.0.1:" + port + "/api/v1/books/book-1/share-links"))
            .timeout(Duration.ofSeconds(5)).GET().build(),
        HttpResponse.BodyHandlers.ofString());

    assertThat(response.statusCode()).isEqualTo(401);
  }

  @Test
  void realApiCreatesReadsListsAndRevokesShareLink() throws Exception {
    HttpResponse<String> login = send("POST", "/api/v1/auth/login",
        "{\"email\":\"demo@echobook.local\",\"password\":\"demo1234\"}", null);
    assertThat(login.statusCode()).isEqualTo(200);
    String bearer = json.readTree(login.body()).at("/data/token").asText();
    HttpResponse<String> books = send("GET", "/api/v1/books", null, bearer);
    String bookId = json.readTree(books.body()).at("/data/0/id").asText();
    String draftId = UUID.randomUUID().toString();
    Timestamp now = Timestamp.from(Instant.now());
    jdbc.sql("""
        INSERT INTO eb_draft (id, book_id, story_id, version, title, status, generated_by, created_at)
        VALUES (:id, :bookId, :storyId, 1, :title, 'GENERATED', 'AI', :now)
        """).param("id", draftId).param("bookId", bookId).param("storyId", UUID.randomUUID().toString())
        .param("title", "端到端分享稿").param("now", now).update();
    jdbc.sql("""
        INSERT INTO eb_draft_paragraph
          (id, draft_id, order_no, paragraph_text, source_quote, needs_confirmation, created_at)
        VALUES (:id, :draftId, 1, :text, :quote, FALSE, :now)
        """).param("id", UUID.randomUUID().toString()).param("draftId", draftId)
        .param("text", "第一段<script>alert(1)</script> & 回忆").param("quote", "讲稿原文")
        .param("now", now).update();

    HttpResponse<String> created = send("POST",
        "/api/v1/books/" + bookId + "/drafts/" + draftId + "/share-links", "", bearer);
    assertThat(created.statusCode()).as(created.body()).isEqualTo(200);
    var createdNode = json.readTree(created.body()).at("/data");
    String id = createdNode.at("/id").asText();
    String url = createdNode.at("/url").asText();
    assertThat(url).startsWith("/s/");

    HttpResponse<String> publicPage = send("GET", url, null, null);
    assertThat(publicPage.statusCode()).isEqualTo(200);
    assertThat(publicPage.headers().firstValue("content-type").orElse(""))
        .startsWith("text/html").containsIgnoringCase("utf-8");
    assertThat(publicPage.body()).contains("端到端分享稿").contains("&lt;script&gt;alert(1)&lt;/script&gt; &amp; 回忆")
        .doesNotContain("<script>alert(1)</script>");

    HttpResponse<String> list = send("GET", "/api/v1/books/" + bookId + "/share-links", null, bearer);
    assertThat(list.statusCode()).isEqualTo(200);
    assertThat(list.body()).contains(id).contains("端到端分享稿")
        .doesNotContain("tokenHash").doesNotContain(url.substring(3));

    HttpResponse<String> revoked = send("DELETE", "/api/v1/books/" + bookId + "/share-links/" + id, null, bearer);
    assertThat(revoked.statusCode()).isEqualTo(200);
    assertThat(send("GET", url, null, null).statusCode()).isEqualTo(404);
  }

  private HttpResponse<String> send(String method, String path, String body, String bearer) throws Exception {
    HttpRequest.Builder request = HttpRequest.newBuilder(URI.create("http://127.0.0.1:" + port + path))
        .timeout(Duration.ofSeconds(5)).header("Content-Type", "application/json");
    if (bearer != null) request.header("Authorization", "Bearer " + bearer);
    if ("POST".equals(method)) {
      request.POST(HttpRequest.BodyPublishers.ofString(body == null ? "" : body));
    } else if ("DELETE".equals(method)) {
      request.DELETE();
    } else {
      request.GET();
    }
    return http.send(request.build(), HttpResponse.BodyHandlers.ofString());
  }
}
