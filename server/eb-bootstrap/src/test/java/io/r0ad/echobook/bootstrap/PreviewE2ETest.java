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
import org.apache.pdfbox.Loader;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.text.PDFTextStripper;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.test.context.ActiveProfiles;

/** 真实 HTTP：建书 → 三条主题讲述 → 生成目录 → 渲染 PDF 预览 → 再渲染一次保持页数与文本一致。 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@ActiveProfiles("test")
class PreviewE2ETest {

  @LocalServerPort private int port;

  @Autowired private ObjectMapper objectMapper;

  @Autowired private JdbcClient jdbc;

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

  @Test
  void confirmedDraftRevisionDrivesPdfAndSwitchBackToOriginalOrFailsClearly() throws Exception {
    String bookId =
        postJson(
                "/api/v1/books",
                "{\"title\":\"确认后的回忆\",\"subtitle\":\"口述回忆录\"}",
                201)
            .at("/data/id")
            .asText();
    String storyId =
        postJson(
                "/api/v1/books/" + bookId + "/stories",
                "{\"content\":\"小时候，我跟着玩伴在田埂上放过牛，还在河边捉过鱼，那是我最快乐的时光。\","
                    + "\"status\":\"done\"}",
                201)
            .at("/data/id")
            .asText();
    postJson(
        "/api/v1/books/" + bookId + "/stories",
        "{\"content\":\"进厂当了工人，跟着师傅学车床，一干就是十年，后来还带过两个徒弟。\","
            + "\"status\":\"done\"}",
        201);
    postJson(
        "/api/v1/books/" + bookId + "/stories",
        "{\"content\":\"母亲常说，做人要本分，不能占别人便宜，这句话我记了一辈子。\","
            + "\"status\":\"done\"}",
        201);
    postJson("/api/v1/books/" + bookId + "/outline:generate", "", 200);

    JsonNode generated =
        postJson("/api/v1/stories/" + storyId + ":generate-draft", "", 200).at("/data");
    String generatedTitle = generated.at("/title").asText();
    String v1DraftId = generated.at("/id").asText();
    assertThat(generatedTitle).isEqualTo("小时候，我跟着玩伴在田埂上放");
    assertThat(v1DraftId).isNotBlank();

    HttpResponse<byte[]> beforeConfirm = postPdf(bookId);
    String beforeConfirmText = pdfText(beforeConfirm);
    assertThat(beforeConfirmText)
        .contains("放过牛")
        .doesNotContain("田埂上的童年", "清清的河边", "直到今天还记得那阵风");
    JsonNode finalsBeforeConfirm = getJson("/api/v1/books/" + bookId + "/finals", 200).at("/data");
    assertThat(finalForStory(finalsBeforeConfirm, storyId).at("/confirmed").asBoolean()).isFalse();
    assertThat(confirmationCount(bookId)).isZero();

    JsonNode revised =
        postJson(
            "/api/v1/books/" + bookId + "/drafts/" + v1DraftId + ":revise",
            "{\"baseVersion\":1,\"title\":\"田埂上的童年\",\"paragraphs\":["
                + "{\"text\":\"小时候，我常常跟着玩伴在长长的田埂上放牛，还在清清的河边捉鱼。\","
                + "\"sourceQuote\":\"跟着玩伴在田埂上放过牛\"},"
                + "{\"text\":\"那是我最快乐的时光，直到今天还记得那阵风。\","
                + "\"sourceQuote\":\"那是我最快乐的时光\"}]}",
            200);
    String v2DraftId = revised.at("/data/id").asText();
    assertThat(revised.at("/data/version").asInt()).isEqualTo(2);
    assertThat(v2DraftId).isNotEqualTo(v1DraftId);
    assertThat(revised.at("/data/title").asText()).isEqualTo("田埂上的童年");

    JsonNode reviewed = acknowledgePendingFacts(v2DraftId);
    String reviewedDraftId = reviewed.at("/id").asText();
    int reviewedVersion = reviewed.at("/version").asInt();
    assertThat(reviewed.at("/pendingFacts").asInt()).isZero();
    assertThat(reviewed.at("/paragraphs").toString()).contains("直到今天还记得那阵风");

    JsonNode confirmV2 =
        putJson(
            "/api/v1/books/" + bookId + "/stories/" + storyId + "/final",
            "{\"source\":\"DRAFT\",\"draftId\":\"" + reviewedDraftId + "\"}",
            200);
    assertThat(confirmV2.at("/data/confirmed").asBoolean()).isTrue();
    assertThat(confirmV2.at("/data/source").asText()).isEqualTo("DRAFT");
    assertThat(confirmV2.at("/data/draftId").asText()).isEqualTo(reviewedDraftId);
    assertThat(confirmV2.at("/data/draftVersion").asInt()).isEqualTo(reviewedVersion);
    assertThat(confirmV2.at("/data/revision").asInt()).isEqualTo(1);

    JsonNode finalsAfterConfirm =
        getJson("/api/v1/books/" + bookId + "/finals", 200).at("/data");
    String confirmedText = pdfText(postPdf(bookId));
    assertThat(confirmedText)
        .contains("田埂上的童年", "小时候，我常常跟着玩伴在长长的田埂上放牛", "清清的河边",
            "直到今天还记得那阵风")
        .doesNotContain("小时候，我跟着玩伴在田埂上放", "放过牛", "还在河边捉过鱼");
    assertThat(getJson("/api/v1/books/" + bookId + "/finals", 200).at("/data"))
        .isEqualTo(finalsAfterConfirm);
    assertThat(confirmationCount(bookId)).isEqualTo(1);

    JsonNode switchToOriginal =
        putJson(
            "/api/v1/books/" + bookId + "/stories/" + storyId + "/final",
            "{\"source\":\"ORIGINAL\"}",
            200);
    assertThat(switchToOriginal.at("/data/source").asText()).isEqualTo("ORIGINAL");
    assertThat(switchToOriginal.at("/data/revision").asInt()).isEqualTo(2);
    JsonNode finalsAfterOriginal =
        getJson("/api/v1/books/" + bookId + "/finals", 200).at("/data");

    String restoredText = pdfText(postPdf(bookId));
    assertThat(restoredText)
        .contains("放过牛", "还在河边捉过鱼")
        .doesNotContain("田埂上的童年", "清清的河边", "直到今天还记得那阵风");
    assertThat(getJson("/api/v1/books/" + bookId + "/finals", 200).at("/data"))
        .isEqualTo(finalsAfterOriginal);
    assertThat(confirmationCount(bookId)).isEqualTo(2);
    assertThat(confirmationMaxRevision(bookId)).isEqualTo(2);

    JsonNode reconfirmV2 =
        putJson(
            "/api/v1/books/" + bookId + "/stories/" + storyId + "/final",
            "{\"source\":\"DRAFT\",\"draftId\":\"" + reviewedDraftId + "\"}",
            200);
    assertThat(reconfirmV2.at("/data/revision").asInt()).isEqualTo(3);
    assertThat(confirmationCount(bookId)).isEqualTo(3);
    assertThat(confirmationMaxRevision(bookId)).isEqualTo(3);

    jdbc.sql("DELETE FROM eb_draft_paragraph WHERE draft_id = :draftId")
        .param("draftId", reviewedDraftId)
        .update();
    jdbc.sql("DELETE FROM eb_draft WHERE id = :draftId")
        .param("draftId", reviewedDraftId)
        .update();
    HttpResponse<byte[]> unavailable = postPdf(bookId);
    String unavailableType = unavailable.headers().firstValue("Content-Type").orElse("");
    String unavailableBody = new String(unavailable.body(), StandardCharsets.UTF_8);
    assertThat(unavailable.statusCode()).isEqualTo(409);
    assertThat(unavailableType).doesNotContain("application/pdf");
    assertThat(unavailableBody).doesNotStartWith("%PDF-");
    assertThat(objectMapper.readTree(unavailableBody).at("/code").asText())
        .isEqualTo("EB-40903");
    assertThat(objectMapper.readTree(unavailableBody).at("/message").asText())
        .contains("已确认的成稿暂不可用");
    assertThat(confirmationCount(bookId)).isEqualTo(3);
    assertThat(confirmationMaxRevision(bookId)).isEqualTo(3);
  }

  @Test
  void unavailableConfirmedDraftOfStoryOutsideOutlineBlocksPreviewWithoutWrites() throws Exception {
    String bookId =
        postJson(
                "/api/v1/books",
                "{\"title\":\"目录外的讲述\",\"subtitle\":\"口述回忆录\"}",
                201)
            .at("/data/id")
            .asText();
    postJson(
        "/api/v1/books/" + bookId + "/stories",
        "{\"content\":\"小时候，我跟着玩伴在田埂上放过牛，还在河边捉过鱼，那是我最快乐的时光。\","
            + "\"status\":\"done\"}",
        201);
    String outsideStoryId =
        postJson(
                "/api/v1/books/" + bookId + "/stories",
                "{\"content\":\"那天我只是在院子里坐了很久，什么也没说。\",\"status\":\"done\"}",
                201)
            .at("/data/id")
            .asText();
    postJson("/api/v1/books/" + bookId + "/outline:generate", "", 200);
    String outlineJson = getJson("/api/v1/books/" + bookId + "/outline", 200).at("/data").toString();
    assertThat(outlineJson).doesNotContain(outsideStoryId);

    JsonNode generated =
        postJson("/api/v1/stories/" + outsideStoryId + ":generate-draft", "", 200).at("/data");
    String outsideDraftId = generated.at("/id").asText();
    assertThat(outsideDraftId).isNotBlank();
    JsonNode confirmed =
        putJson(
            "/api/v1/books/" + bookId + "/stories/" + outsideStoryId + "/final",
            "{\"source\":\"DRAFT\",\"draftId\":\"" + outsideDraftId + "\"}",
            200);
    assertThat(confirmed.at("/data/confirmed").asBoolean()).isTrue();
    assertThat(confirmed.at("/data/revision").asInt()).isEqualTo(1);

    HttpResponse<byte[]> beforeDelete = postPdf(bookId);
    assertThat(beforeDelete.statusCode()).isEqualTo(200);
    assertThat(new String(beforeDelete.body(), 0, 5, StandardCharsets.US_ASCII))
        .isEqualTo("%PDF-");

    jdbc.sql("DELETE FROM eb_draft_paragraph WHERE draft_id = :draftId")
        .param("draftId", outsideDraftId)
        .update();
    jdbc.sql("DELETE FROM eb_draft WHERE id = :draftId")
        .param("draftId", outsideDraftId)
        .update();

    JsonNode finalsWithUnavailable =
        getJson("/api/v1/books/" + bookId + "/finals", 200).at("/data");
    JsonNode outsideStatus = finalForStory(finalsWithUnavailable, outsideStoryId);
    assertThat(outsideStatus.at("/confirmed").asBoolean()).isFalse();
    assertThat(outsideStatus.at("/source").asText()).isEqualTo("DRAFT");
    assertThat(outsideStatus.at("/draftId").asText()).isEqualTo(outsideDraftId);
    assertThat(outsideStatus.at("/draftVersion").isMissingNode() || outsideStatus.at("/draftVersion").isNull())
        .isTrue();
    assertThat(outsideStatus.at("/revision").asInt()).isEqualTo(1);

    HttpResponse<byte[]> blocked = postPdf(bookId);
    String blockedType = blocked.headers().firstValue("Content-Type").orElse("");
    String blockedBody = new String(blocked.body(), StandardCharsets.UTF_8);
    assertThat(blocked.statusCode()).isEqualTo(409);
    assertThat(blockedType).doesNotContain("application/pdf");
    assertThat(blockedBody).doesNotStartWith("%PDF-");
    assertThat(objectMapper.readTree(blockedBody).at("/code").asText()).isEqualTo("EB-40903");
    assertThat(confirmationCount(bookId)).isEqualTo(1);
    assertThat(confirmationMaxRevision(bookId)).isEqualTo(1);
    assertThat(getJson("/api/v1/books/" + bookId + "/finals", 200).at("/data"))
        .isEqualTo(finalsWithUnavailable);
  }

  private JsonNode postJson(String path, String body, int expectedStatus) throws Exception {
    return sendJson("POST", path, body, expectedStatus);
  }

  private JsonNode acknowledgePendingFacts(String draftId) throws Exception {
    JsonNode facts = getJson("/api/v1/drafts/" + draftId + "/facts", 200).at("/data");
    while (facts.at("/pendingFacts").asInt() > 0) {
      String factId = null;
      for (JsonNode fact : facts.at("/facts")) {
        if ("PENDING".equals(fact.at("/resolution").asText())) {
          factId = fact.at("/id").asText();
          break;
        }
      }
      assertThat(factId).isNotNull();
      JsonNode resolved =
          postJson(
                  "/api/v1/drafts/" + facts.at("/draftId").asText() + ":resolve-fact",
                  "{\"factId\":\"" + factId + "\",\"action\":\"confirm\",\"baseVersion\":"
                      + facts.at("/version").asInt() + "}",
                  200)
              .at("/data");
      facts = getJson("/api/v1/drafts/" + resolved.at("/id").asText() + "/facts", 200).at("/data");
    }
    return getJson("/api/v1/drafts/" + facts.at("/draftId").asText(), 200).at("/data");
  }

  private JsonNode putJson(String path, String body, int expectedStatus) throws Exception {
    return sendJson("PUT", path, body, expectedStatus);
  }

  private JsonNode sendJson(String method, String path, String body, int expectedStatus)
      throws Exception {
    HttpRequest request = HttpRequest.newBuilder(URI.create("http://localhost:" + port + path))
        .header("Content-Type", "application/json")
        .header("X-Demo-User", DevLiteSeed.DEMO_EMAIL)
        .method(method, HttpRequest.BodyPublishers.ofString(body, StandardCharsets.UTF_8))
        .timeout(Duration.ofSeconds(15))
        .build();
    HttpResponse<String> response = http.send(request, HttpResponse.BodyHandlers.ofString());
    assertThat(response.statusCode())
        .as("%s %s -> %s", method, path, response.body())
        .isEqualTo(expectedStatus);
    return objectMapper.readTree(response.body());
  }

  private JsonNode getJson(String path, int expectedStatus) throws Exception {
    HttpRequest request =
        HttpRequest.newBuilder(URI.create("http://localhost:" + port + path))
            .header("X-Demo-User", DevLiteSeed.DEMO_EMAIL)
            .GET()
            .timeout(Duration.ofSeconds(15))
            .build();
    HttpResponse<String> response = http.send(request, HttpResponse.BodyHandlers.ofString());
    assertThat(response.statusCode())
        .as("GET %s -> %s", path, response.body())
        .isEqualTo(expectedStatus);
    return objectMapper.readTree(response.body());
  }

  private String pdfText(HttpResponse<byte[]> response) throws Exception {
    assertThat(response.statusCode()).isEqualTo(200);
    assertThat(response.headers().firstValue("Content-Type").orElse(""))
        .contains("application/pdf");
    assertThat(new String(response.body(), 0, 5, StandardCharsets.US_ASCII)).isEqualTo("%PDF-");
    try (PDDocument document = Loader.loadPDF(response.body())) {
      return new PDFTextStripper().getText(document);
    }
  }

  private JsonNode finalForStory(JsonNode finals, String storyId) {
    for (JsonNode entry : finals) {
      if (entry.at("/storyId").asText().equals(storyId)) {
        return entry;
      }
    }
    throw new AssertionError("未找到讲述的最终稿状态: " + storyId);
  }

  private int confirmationCount(String bookId) {
    return jdbc.sql("SELECT COUNT(*) FROM eb_story_confirmation WHERE book_id = :bookId")
        .param("bookId", bookId)
        .query(Integer.class)
        .single();
  }

  private int confirmationMaxRevision(String bookId) {
    return jdbc.sql(
            "SELECT COALESCE(MAX(revision), 0) FROM eb_story_confirmation WHERE book_id = :bookId")
        .param("bookId", bookId)
        .query(Integer.class)
        .single();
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
