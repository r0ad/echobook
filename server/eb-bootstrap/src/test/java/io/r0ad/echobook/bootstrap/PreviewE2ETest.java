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
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.test.context.ActiveProfiles;

/** 真实 HTTP：建书 → 三条主题讲述 → 生成目录 → 渲染 PDF 预览 → 再渲染一次保持页数与文本一致。 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@ActiveProfiles("test")
class PreviewE2ETest {

  @LocalServerPort private int port;

  @Autowired private ObjectMapper objectMapper;

  private final HttpClient http =
      HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(5)).build();

  @Test
  void rendersPdfForGeneratedOutline() throws Exception {
    String bookId = postJson("/api/v1/books",
        "{\"title\":\"我的一生\",\"subtitle\":\"口述回忆录\"}", 201).at("/data/id").asText();
    assertThat(bookId).isNotBlank();

    postJson("/api/v1/books/" + bookId + "/stories",
        "{\"content\":\"小时候，我跟着玩伴在田埂上放过牛，还在河边捉过鱼，那是我最快乐的时光。\","
            + "\"status\":\"done\"}", 201);
    postJson("/api/v1/books/" + bookId + "/stories",
        "{\"content\":\"进厂当了工人，跟着师傅学车床，一干就是十年，后来还带过两个徒弟。\","
            + "\"status\":\"done\"}", 201);
    postJson("/api/v1/books/" + bookId + "/stories",
        "{\"content\":\"母亲常说，做人要本分，不能占别人便宜，这句话我记了一辈子。\","
            + "\"status\":\"done\"}", 201);

    postJson("/api/v1/books/" + bookId + "/outline:generate", "", 200);

    HttpResponse<byte[]> first = postPdf(bookId);
    assertThat(first.statusCode()).isEqualTo(200);
    assertThat(first.headers().firstValue("Content-Type").orElse(""))
        .contains("application/pdf");
    assertThat(first.headers().firstValue("Content-Disposition").orElse(""))
        .contains("preview-" + bookId + ".pdf");
    String firstPages = first.headers().firstValue("X-Preview-Pages").orElse("");
    assertThat(firstPages).isNotBlank();
    assertThat(Integer.parseInt(firstPages)).isGreaterThanOrEqualTo(5);
    assertThat(new String(first.body(), 0, 5, StandardCharsets.US_ASCII)).isEqualTo("%PDF-");

    String firstText;
    int pageCount;
    try (PDDocument document = Loader.loadPDF(first.body())) {
      pageCount = document.getNumberOfPages();
      firstText = new PDFTextStripper().getText(document);
    }
    assertThat(pageCount).isEqualTo(Integer.parseInt(firstPages));
    assertThat(firstText).contains("我的一生");
    assertThat(firstText).contains("目录");
    assertThat(firstText).contains("童年");
    assertThat(firstText).contains("职业");
    assertThat(firstText).contains("田埂");

    HttpResponse<byte[]> second = postPdf(bookId);
    assertThat(second.statusCode()).isEqualTo(200);
    assertThat(second.headers().firstValue("X-Preview-Pages").orElse(""))
        .isEqualTo(firstPages);
    try (PDDocument document = Loader.loadPDF(second.body())) {
      assertThat(new PDFTextStripper().getText(document)).isEqualTo(firstText);
    }
  }

  @Test
  void unknownUserIsRejected() throws Exception {
    HttpRequest request = HttpRequest.newBuilder(
            URI.create("http://localhost:" + port + "/api/v1/books/b-1:render-preview"))
        .header("X-Demo-User", "nobody@echobook.local")
        .POST(HttpRequest.BodyPublishers.noBody())
        .timeout(Duration.ofSeconds(15))
        .build();
    HttpResponse<String> response = http.send(request, HttpResponse.BodyHandlers.ofString());
    assertThat(response.statusCode()).isEqualTo(401);
    assertThat(objectMapper.readTree(response.body()).at("/code").asText())
        .isEqualTo("EB-40101");
  }

  private JsonNode postJson(String path, String body, int expectedStatus) throws Exception {
    HttpRequest request = HttpRequest.newBuilder(URI.create("http://localhost:" + port + path))
        .header("Content-Type", "application/json")
        .header("X-Demo-User", DevLiteSeed.DEMO_EMAIL)
        .POST(HttpRequest.BodyPublishers.ofString(body, StandardCharsets.UTF_8))
        .timeout(Duration.ofSeconds(15))
        .build();
    HttpResponse<String> response = http.send(request, HttpResponse.BodyHandlers.ofString());
    assertThat(response.statusCode())
        .as("POST %s -> %s", path, response.body())
        .isEqualTo(expectedStatus);
    return objectMapper.readTree(response.body());
  }

  private HttpResponse<byte[]> postPdf(String bookId) throws Exception {
    HttpRequest request = HttpRequest.newBuilder(
            URI.create("http://localhost:" + port + "/api/v1/books/" + bookId + ":render-preview"))
        .header("X-Demo-User", DevLiteSeed.DEMO_EMAIL)
        .POST(HttpRequest.BodyPublishers.noBody())
        .timeout(Duration.ofSeconds(30))
        .build();
    return http.send(request, HttpResponse.BodyHandlers.ofByteArray());
  }
}
