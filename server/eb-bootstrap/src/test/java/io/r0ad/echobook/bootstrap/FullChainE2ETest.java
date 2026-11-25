package io.r0ad.echobook.bootstrap;

import static org.assertj.core.api.Assertions.assertThat;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.List;
import javax.imageio.ImageIO;
import org.apache.pdfbox.Loader;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.text.PDFTextStripper;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.test.context.ActiveProfiles;

/**
 * P1 主路径总闸：一条请求序列走完 建书 → 文字 → 照片 → 会话 → 记忆 → 成稿 → 目录 → PDF 预览。
 * 真实启动服务端（随机端口），所有调用走 HTTP；AI 在 test profile 下为 stub，断言只看可重复的引文与结构。
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@ActiveProfiles("test")
class FullChainE2ETest {

  private static final String BOUNDARY = "----echobookBoundary";

  @LocalServerPort private int port;

  @Autowired private ObjectMapper objectMapper;

  private final HttpClient http =
      HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(5)).build();

  @Test
  void fullChainFromTextToPdfPreview() throws Exception {
    // 1) 建书
    String bookId =
        postJson("/api/v1/books", "{\"title\":\"我的一生\",\"subtitle\":\"口述回忆录\"}", 201)
            .at("/data/id")
            .asText();
    assertThat(bookId).isNotBlank();

    // 2) 写一条讲述（含童年/父母/地点细节，供抽取与引用）
    String content =
        "小时候最难忘的事，是跟着父亲去城南电影院。那天下着小雨，我们走了很远的路。母亲在家做饭，等我们回来。";
    String storyId =
        postJson(
                "/api/v1/books/" + bookId + "/stories",
                objectMapper.writeValueAsString(
                    java.util.Map.of("content", content, "status", "done")),
                201)
            .at("/data/id")
            .asText();
    assertThat(storyId).isNotBlank();

    // 3) 上传照片并回读
    byte[] png = tinyPng();
    JsonNode asset =
        uploadPng("/api/v1/books/" + bookId + "/assets", "photo.png", png);
    String assetUrl = asset.at("/data/url").asText();
    assertThat(assetUrl).startsWith("/api/v1/assets/");
    HttpResponse<byte[]> fetched = getBytes(assetUrl);
    assertThat(fetched.statusCode()).isEqualTo(200);
    assertThat(fetched.headers().firstValue("Content-Type").orElse("")).contains("image/png");
    assertThat(fetched.body()).isEqualTo(png);

    // 4) 会话追问
    String conversationId =
        postJson("/api/v1/books/" + bookId + "/conversations", "{}", 201)
            .at("/data/id")
            .asText();
    JsonNode turn =
        postJson(
            "/api/v1/conversations/" + conversationId + "/messages",
            "{\"content\":\"那天看的什么电影？\"}",
            201);
    String reply = turn.at("/data/reply/content").asText();
    assertThat(reply).isNotBlank();
    int open = reply.indexOf('「');
    int close = reply.indexOf('」');
    if (open >= 0 && close > open) {
      assertThat(content).contains(reply.substring(open + 1, close));
    } else {
      assertThat(reply).startsWith("先从");
    }
    String turnId = turn.at("/data/userMessage/turnId").asText();
    assertThat(turn.at("/data/reply/turnId").asText()).isEqualTo(turnId);

    // 5) 记忆抽取与确认
    JsonNode memories = postJson("/api/v1/stories/" + storyId + ":extract-memories", "", 200);
    assertThat(memories.at("/data").isArray()).isTrue();
    assertThat(memories.at("/data").size()).isGreaterThan(0);
    String memoryId = memories.at("/data/0/id").asText();
    assertThat(memories.at("/data/0/status").asText()).isEqualTo("pending");
    JsonNode confirmed = postJson("/api/v1/memories/" + memoryId + ":confirm", "", 200);
    assertThat(confirmed.at("/data/status").asText()).isEqualTo("confirmed");

    // 6) 引用优先成稿：每段出处必须是原文子串
    JsonNode draft = postJson("/api/v1/stories/" + storyId + ":generate-draft", "", 200);
    JsonNode paragraphs = draft.at("/data/paragraphs");
    assertThat(paragraphs.isArray()).isTrue();
    assertThat(paragraphs.size()).isGreaterThan(0);
    for (JsonNode paragraph : paragraphs) {
      String quote = paragraph.at("/sourceQuote").asText();
      assertThat(quote).isNotBlank();
      assertThat(content).contains(quote);
      assertThat(paragraph.at("/text").asText()).isNotBlank();
    }

    // 7) 12 主题目录：至少一章，缺口 = 12 - 已覆盖
    JsonNode outline = postJson("/api/v1/books/" + bookId + "/outline:generate", "", 200);
    JsonNode chapters = outline.at("/data/chapters");
    assertThat(chapters.isArray()).isTrue();
    assertThat(chapters.size()).isGreaterThan(0);
    int covered = chapters.size();
    assertThat(outline.at("/data/gaps").size()).isEqualTo(12 - covered);

    // 8) PDF 预览：封面 + 目录 + 章，文本可回溯；重复渲染确定性
    HttpResponse<byte[]> first = postPdf(bookId);
    assertThat(first.statusCode()).isEqualTo(200);
    assertThat(first.headers().firstValue("Content-Type").orElse(""))
        .contains("application/pdf");
    assertThat(new String(first.body(), 0, 5, StandardCharsets.US_ASCII)).isEqualTo("%PDF-");
    int pages = Integer.parseInt(first.headers().firstValue("X-Preview-Pages").orElse("0"));
    assertThat(pages).isGreaterThanOrEqualTo(covered + 2);
    String text;
    try (PDDocument document = Loader.loadPDF(first.body())) {
      assertThat(document.getNumberOfPages()).isEqualTo(pages);
      text = new PDFTextStripper().getText(document);
    }
    assertThat(text).contains("我的一生");
    assertThat(text).contains("目录");
    assertThat(text).contains(chapters.get(0).at("/title").asText());
    assertThat(text).contains("城南电影院");

    HttpResponse<byte[]> second = postPdf(bookId);
    assertThat(second.headers().firstValue("X-Preview-Pages").orElse(""))
        .isEqualTo(String.valueOf(pages));
    try (PDDocument document = Loader.loadPDF(second.body())) {
      assertThat(new PDFTextStripper().getText(document)).isEqualTo(text);
    }
  }

  @Test
  void unknownUserIsRejectedAtEveryEntry() throws Exception {
    for (String path :
        List.of(
            "/api/v1/books",
            "/api/v1/books/b-1/conversations",
            "/api/v1/stories/s-1:extract-memories",
            "/api/v1/stories/s-1:generate-draft",
            "/api/v1/books/b-1/outline:generate",
            "/api/v1/books/b-1:render-preview")) {
      String body = path.equals("/api/v1/books") ? "{\"title\":\"x\"}" : "";
      HttpResponse<String> response = callAs(path, "nobody@echobook.local", body);
      assertThat(response.statusCode()).as("POST %s", path).isEqualTo(401);
      assertThat(objectMapper.readTree(response.body()).at("/code").asText())
          .isEqualTo("EB-40101");
    }
  }

  private JsonNode postJson(String path, String body, int expectedStatus) throws Exception {
    HttpRequest request =
        HttpRequest.newBuilder(uri(path))
            .header("Content-Type", "application/json")
            .header("X-Demo-User", DevLiteSeed.DEMO_EMAIL)
            .POST(HttpRequest.BodyPublishers.ofString(body, StandardCharsets.UTF_8))
            .timeout(Duration.ofSeconds(20))
            .build();
    HttpResponse<String> response = http.send(request, HttpResponse.BodyHandlers.ofString());
    assertThat(response.statusCode()).as("POST %s -> %s", path, response.body())
        .isEqualTo(expectedStatus);
    return objectMapper.readTree(response.body());
  }

  private HttpResponse<String> callAs(String path, String user, String body) throws Exception {
    HttpRequest request =
        HttpRequest.newBuilder(uri(path))
            .header("Content-Type", "application/json")
            .header("X-Demo-User", user)
            .POST(
                body.isEmpty()
                    ? HttpRequest.BodyPublishers.noBody()
                    : HttpRequest.BodyPublishers.ofString(body, StandardCharsets.UTF_8))
            .timeout(Duration.ofSeconds(20))
            .build();
    return http.send(request, HttpResponse.BodyHandlers.ofString());
  }

  private JsonNode uploadPng(String path, String filename, byte[] bytes) throws Exception {
    ByteArrayOutputStream out = new ByteArrayOutputStream();
    out.write(("--" + BOUNDARY + "\r\n").getBytes(StandardCharsets.US_ASCII));
    out.write(
        ("Content-Disposition: form-data; name=\"file\"; filename=\"" + filename + "\"\r\n")
            .getBytes(StandardCharsets.US_ASCII));
    out.write("Content-Type: image/png\r\n\r\n".getBytes(StandardCharsets.US_ASCII));
    out.write(bytes);
    out.write(("\r\n--" + BOUNDARY + "--\r\n").getBytes(StandardCharsets.US_ASCII));

    HttpRequest request =
        HttpRequest.newBuilder(uri(path))
            .header("Content-Type", "multipart/form-data; boundary=" + BOUNDARY)
            .header("X-Demo-User", DevLiteSeed.DEMO_EMAIL)
            .POST(HttpRequest.BodyPublishers.ofByteArray(out.toByteArray()))
            .timeout(Duration.ofSeconds(20))
            .build();
    HttpResponse<String> response = http.send(request, HttpResponse.BodyHandlers.ofString());
    assertThat(response.statusCode()).as("upload -> %s", response.body()).isEqualTo(201);
    return objectMapper.readTree(response.body());
  }

  private HttpResponse<byte[]> getBytes(String path) throws Exception {
    HttpRequest request =
        HttpRequest.newBuilder(uri(path))
            .header("X-Demo-User", DevLiteSeed.DEMO_EMAIL)
            .GET()
            .timeout(Duration.ofSeconds(20))
            .build();
    return http.send(request, HttpResponse.BodyHandlers.ofByteArray());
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

  private static byte[] tinyPng() throws Exception {
    BufferedImage image = new BufferedImage(2, 3, BufferedImage.TYPE_INT_RGB);
    ByteArrayOutputStream out = new ByteArrayOutputStream();
    assertThat(ImageIO.write(image, "png", out)).isTrue();
    return out.toByteArray();
  }
}
