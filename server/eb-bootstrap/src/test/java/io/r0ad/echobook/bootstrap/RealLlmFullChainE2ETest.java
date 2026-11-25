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
import org.apache.pdfbox.Loader;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.text.PDFTextStripper;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.test.context.ActiveProfiles;

/**
 * 真实模型的全链冒烟：需要 DEEPSEEK_API_KEY，默认被 surefire 的 excludedGroups=real-llm 排除。
 * 运行：DEEPSEEK_API_KEY=... ./mvnw -B -pl eb-bootstrap -Dgroups=real-llm -DexcludedGroups= -Dtest=RealLlmFullChainE2ETest test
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
class RealLlmFullChainE2ETest {

  @LocalServerPort private int port;

  @Autowired private ObjectMapper objectMapper;

  private final HttpClient http =
      HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(5)).build();

  @Test
  void realModelReplySurvivesTheWholeChain() throws Exception {
    String bookId =
        postJson("/api/v1/books", "{\"title\":\"真实模型全链\",\"subtitle\":\"smoke\"}", 201)
            .at("/data/id")
            .asText();
    String content = "小时候最难忘的事，是跟着父亲去城南电影院。那天下着小雨，我们走了很远的路。";
    String storyId =
        postJson(
                "/api/v1/books/" + bookId + "/stories",
                objectMapper.writeValueAsString(
                    java.util.Map.of("content", content, "status", "done")),
                201)
            .at("/data/id")
            .asText();

    String conversationId =
        postJson("/api/v1/books/" + bookId + "/conversations", "{}", 201)
            .at("/data/id")
            .asText();
    JsonNode turn =
        postJson(
            "/api/v1/conversations/" + conversationId + "/messages",
            "{\"content\":\"那家电影院后来拆了\"}",
            201);
    String reply = turn.at("/data/reply/content").asText();
    assertThat(reply).isNotBlank();
    assertThat(reply).doesNotStartWith("[降级]");

    JsonNode memories = postJson("/api/v1/stories/" + storyId + ":extract-memories", "", 200);
    assertThat(memories.at("/data").size()).isGreaterThan(0);

    JsonNode draft = postJson("/api/v1/stories/" + storyId + ":generate-draft", "", 200);
    assertThat(draft.at("/data/paragraphs").size()).isGreaterThan(0);
    for (JsonNode paragraph : draft.at("/data/paragraphs")) {
      assertThat(content).contains(paragraph.at("/sourceQuote").asText());
    }

    JsonNode outline = postJson("/api/v1/books/" + bookId + "/outline:generate", "", 200);
    assertThat(outline.at("/data/chapters").size()).isGreaterThan(0);

    HttpResponse<byte[]> pdf = postPdf(bookId);
    assertThat(pdf.statusCode()).isEqualTo(200);
    assertThat(new String(pdf.body(), 0, 5, StandardCharsets.US_ASCII)).isEqualTo("%PDF-");
    try (PDDocument document = Loader.loadPDF(pdf.body())) {
      String text = new PDFTextStripper().getText(document);
      assertThat(text).contains("真实模型全链");
      assertThat(text).contains("城南电影院");
    }
  }

  private JsonNode postJson(String path, String body, int expectedStatus) throws Exception {
    HttpRequest request =
        HttpRequest.newBuilder(uri(path))
            .header("Content-Type", "application/json")
            .header("X-Demo-User", DevLiteSeed.DEMO_EMAIL)
            .POST(HttpRequest.BodyPublishers.ofString(body, StandardCharsets.UTF_8))
            .timeout(Duration.ofSeconds(30))
            .build();
    HttpResponse<String> response = http.send(request, HttpResponse.BodyHandlers.ofString());
    assertThat(response.statusCode()).as("POST %s -> %s", path, response.body())
        .isEqualTo(expectedStatus);
    return objectMapper.readTree(response.body());
  }

  private HttpResponse<byte[]> postPdf(String bookId) throws Exception {
    HttpRequest request =
        HttpRequest.newBuilder(uri("/api/v1/books/" + bookId + ":render-preview"))
            .header("X-Demo-User", DevLiteSeed.DEMO_EMAIL)
            .POST(HttpRequest.BodyPublishers.noBody())
            .timeout(Duration.ofSeconds(30))
            .build();
    return http.send(request, HttpResponse.BodyHandlers.ofByteArray());
  }

  private URI uri(String path) {
    return URI.create("http://localhost:" + port + path);
  }
}
