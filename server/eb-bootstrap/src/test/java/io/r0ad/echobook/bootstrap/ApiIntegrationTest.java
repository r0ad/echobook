package io.r0ad.echobook.bootstrap;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;
import io.r0ad.echobook.domain.user.User;
import io.r0ad.echobook.domain.user.UserRepository;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;
import javax.imageio.ImageIO;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class ApiIntegrationTest {

  @Autowired private MockMvc mockMvc;
  @Autowired private ObjectMapper objectMapper;
  @Autowired private UserRepository users;
  @Autowired private JdbcTemplate jdbc;
  @Autowired private io.r0ad.echobook.application.book.BookLifecycleService lifecycle;

  @Test
  void metaReturnsEnvelopeAndEchoesRequestId() throws Exception {
    mockMvc
        .perform(get("/api/v1/meta").header("X-Request-Id", "test-123"))
        .andExpect(status().isOk())
        .andExpect(header().string("X-Request-Id", "test-123"))
        .andExpect(jsonPath("$.code").value("0"))
        .andExpect(jsonPath("$.data.app").value("echobook"))
        .andExpect(jsonPath("$.data.ai.mode").value("stub"))
        .andExpect(jsonPath("$.data.ai.model").isNotEmpty())
        .andExpect(jsonPath("$.data.ai.apiKey").doesNotExist())
        .andExpect(jsonPath("$.requestId").value("test-123"));
  }

  @Test
  void createBookThenListAndGet() throws Exception {
    String bookId = createBook("我的第一本书");

    mockMvc
        .perform(get("/api/v1/books").header("X-Demo-User", DevLiteSeed.DEMO_EMAIL))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.code").value("0"))
        .andExpect(jsonPath("$.data[?(@.id=='" + bookId + "')]").exists());

    mockMvc
        .perform(get("/api/v1/books/" + bookId).header("X-Demo-User", DevLiteSeed.DEMO_EMAIL))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.data.title").value("我的第一本书"));
  }

  @Test
  void invalidBookPayloadReturns400() throws Exception {
    mockMvc
        .perform(
            post("/api/v1/books")
                .header("X-Demo-User", DevLiteSeed.DEMO_EMAIL)
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"title\":\"\"}"))
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.code").value("EB-40001"));
  }

  @Test
  void unknownUserReturns401() throws Exception {
    mockMvc
        .perform(get("/api/v1/books").header("X-Demo-User", "nobody@echobook.local"))
        .andExpect(status().isUnauthorized())
        .andExpect(jsonPath("$.code").value("EB-40101"));
  }

  @Test
  void nonMemberGets404() throws Exception {
    String bookId = createBook("只属于演示用户的书");
    String otherId = UUID.randomUUID().toString();
    users.save(new User(otherId, "other@echobook.local", "其他用户", Instant.now()));

    mockMvc
        .perform(get("/api/v1/books/" + bookId).header("X-Demo-User", "other@echobook.local"))
        .andExpect(status().isNotFound())
        .andExpect(jsonPath("$.code").value("EB-40401"));
  }

  @Test
  void writeStoryAndRejectShortStory() throws Exception {
    String bookId = createBook("讲述测试");
    String content = "一九七六年的夏天，我在村口第一次看见火车，那天很热，铁轨亮得晃眼。";

    mockMvc
        .perform(
            post("/api/v1/books/" + bookId + "/stories")
                .header("X-Demo-User", DevLiteSeed.DEMO_EMAIL)
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(java.util.Map.of("content", content))))
        .andExpect(status().isCreated())
        .andExpect(jsonPath("$.data.wordCount").value(content.length()));

    mockMvc
        .perform(
            post("/api/v1/books/" + bookId + "/stories")
                .header("X-Demo-User", DevLiteSeed.DEMO_EMAIL)
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"content\":\"太短\"}"))
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.code").value("EB-40002"));
  }

  @Test
  void uploadPngThenDownloadIt() throws Exception {
    String bookId = createBook("照片测试");
    byte[] png = png(2, 3);

    MvcResult result =
        mockMvc
            .perform(
                multipart("/api/v1/books/" + bookId + "/assets")
                    .file(new MockMultipartFile("file", "a.png", "image/png", png))
                    .header("X-Demo-User", DevLiteSeed.DEMO_EMAIL))
            .andExpect(status().isCreated())
            .andExpect(jsonPath("$.data.width").value(2))
            .andExpect(jsonPath("$.data.height").value(3))
            .andReturn();

    JsonNode body = objectMapper.readTree(result.getResponse().getContentAsString());
    String url = body.path("data").path("url").asText();
    byte[] downloaded =
        mockMvc
            .perform(get(url).header("X-Demo-User", DevLiteSeed.DEMO_EMAIL))
            .andExpect(status().isOk())
            .andExpect(header().string("Content-Type", "image/png"))
            .andReturn()
            .getResponse()
            .getContentAsByteArray();
    assertThat(downloaded).isEqualTo(png);
  }

  @Test
  void listAssetsReturnsOnlyCurrentBookMetadataForMember() throws Exception {
    String bookId = createBook("照片列表测试");
    String otherBookId = createBook("另一本照片列表测试");
    uploadAsset(bookId, "first.png", png(2, 3));
    uploadAsset(bookId, "second.png", png(4, 5));
    uploadAsset(otherBookId, "other.png", png(1, 1));

    mockMvc
        .perform(
            get("/api/v1/books/" + bookId + "/assets")
                .header("X-Demo-User", DevLiteSeed.DEMO_EMAIL))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.code").value("0"))
        .andExpect(jsonPath("$.data.length()").value(2))
        .andExpect(jsonPath("$.data[?(@.filename=='first.png')]").exists())
        .andExpect(jsonPath("$.data[?(@.filename=='second.png')]").exists())
        .andExpect(jsonPath("$.data[?(@.filename=='other.png')]").doesNotExist())
        .andExpect(jsonPath("$.data[0].id").isNotEmpty())
        .andExpect(jsonPath("$.data[0].bookId").value(bookId))
        .andExpect(jsonPath("$.data[0].filename").isNotEmpty())
        .andExpect(jsonPath("$.data[0].mime").value("image/png"))
        .andExpect(jsonPath("$.data[0].size").isNumber())
        .andExpect(jsonPath("$.data[0].width").isNumber())
        .andExpect(jsonPath("$.data[0].height").isNumber())
        .andExpect(jsonPath("$.data[0].url").value(org.hamcrest.Matchers.startsWith("/api/v1/assets/")))
        .andExpect(jsonPath("$.data[0].storageKey").doesNotExist())
        .andExpect(jsonPath("$.data[0].sha256").doesNotExist())
        .andExpect(jsonPath("$.data[0].uploaderId").doesNotExist());
  }

  @Test
  void listAssetsRejectsNonMemberAndAnonymous() throws Exception {
    String bookId = createBook("照片权限测试");
    uploadAsset(bookId, "private.png", png(1, 1));
    String otherEmail = "photos-other-" + UUID.randomUUID() + "@echobook.local";
    users.save(new User(UUID.randomUUID().toString(), otherEmail, "其他用户", Instant.now()));

    mockMvc
        .perform(get("/api/v1/books/" + bookId + "/assets").header("X-Demo-User", otherEmail))
        .andExpect(status().isNotFound())
        .andExpect(jsonPath("$.code").value("EB-40401"));

    mockMvc
        .perform(get("/api/v1/books/" + bookId + "/assets"))
        .andExpect(status().isUnauthorized())
        .andExpect(jsonPath("$.data").doesNotExist());
  }

  @Test
  void oversizedUploadReturns413() throws Exception {
    String bookId = createBook("大文件测试");
    byte[] tooBig = new byte[10 * 1024 * 1024 + 1];

    mockMvc
        .perform(
            multipart("/api/v1/books/" + bookId + "/assets")
                .file(new MockMultipartFile("file", "big.png", "image/png", tooBig))
                .header("X-Demo-User", DevLiteSeed.DEMO_EMAIL))
        .andExpect(status().isPayloadTooLarge())
        .andExpect(jsonPath("$.code").value("EB-41301"));
  }

  @Test
  void ownerAddsReaderThenPromotesToStoryteller() throws Exception {
    String otherEmail = "family-" + UUID.randomUUID() + "@echobook.local";
    users.save(new User(UUID.randomUUID().toString(), otherEmail, "Family", Instant.now(), null));
    String bookId = createBook("Family Stories");
    String addJson = "{\"email\":\"" + otherEmail + "\",\"role\":\"READER\"}";

    MvcResult added = mockMvc.perform(post("/api/v1/books/" + bookId + "/members")
            .header("X-Demo-User", DevLiteSeed.DEMO_EMAIL)
            .contentType(MediaType.APPLICATION_JSON).content(addJson))
        .andExpect(status().isCreated())
        .andExpect(jsonPath("$.data.role").value("READER"))
        .andReturn();
    String memberId = objectMapper.readTree(added.getResponse().getContentAsString())
        .path("data").path("userId").asText();

    mockMvc.perform(post("/api/v1/books/" + bookId + "/stories")
            .header("X-Demo-User", otherEmail)
            .contentType(MediaType.APPLICATION_JSON)
            .content(objectMapper.writeValueAsString(java.util.Map.of("content", "A reader must not be allowed to add a story."))))
        .andExpect(status().isForbidden());

    mockMvc.perform(put("/api/v1/books/" + bookId + "/members/" + memberId)
            .header("X-Demo-User", DevLiteSeed.DEMO_EMAIL)
            .contentType(MediaType.APPLICATION_JSON).content("{\"role\":\"STORYTELLER\"}"))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.data.role").value("STORYTELLER"));

    mockMvc.perform(post("/api/v1/books/" + bookId + "/stories")
            .header("X-Demo-User", otherEmail)
            .contentType(MediaType.APPLICATION_JSON)
            .content(objectMapper.writeValueAsString(java.util.Map.of("content", "A storyteller can now add a family story."))))
        .andExpect(status().isCreated());

    mockMvc.perform(delete("/api/v1/books/" + bookId + "/members/" + memberId)
            .header("X-Demo-User", DevLiteSeed.DEMO_EMAIL))
        .andExpect(status().isOk());
  }

  @Test
  void ownerInviteIsSingleUseAndGrantsInvitedRole() throws Exception {
    String bookId = createBook("Invite Family Book");
    MvcResult inviteResult = mockMvc.perform(post("/api/v1/books/" + bookId + "/invites")
            .header("X-Demo-User", DevLiteSeed.DEMO_EMAIL)
            .contentType(MediaType.APPLICATION_JSON)
            .content("{\"role\":\"STORYTELLER\",\"expiresInHours\":24}"))
        .andExpect(status().isCreated())
        .andExpect(jsonPath("$.data.role").value("STORYTELLER"))
        .andExpect(jsonPath("$.data.expiresAt").isNotEmpty())
        .andReturn();
    String token = objectMapper.readTree(inviteResult.getResponse().getContentAsString())
        .path("data").path("token").asText();

    String firstEmail = "invitee-" + UUID.randomUUID() + "@echobook.local";
    String secondEmail = "late-" + UUID.randomUUID() + "@echobook.local";
    users.save(new User(UUID.randomUUID().toString(), firstEmail, "Invitee", Instant.now(), null));
    users.save(new User(UUID.randomUUID().toString(), secondEmail, "Late", Instant.now(), null));

    mockMvc.perform(post("/api/v1/invites/" + token + "/accept")
            .header("X-Demo-User", firstEmail))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.data.bookId").value(bookId));
    mockMvc.perform(get("/api/v1/books/" + bookId).header("X-Demo-User", firstEmail))
        .andExpect(status().isOk());
    mockMvc.perform(post("/api/v1/books/" + bookId + "/stories")
            .header("X-Demo-User", firstEmail)
            .contentType(MediaType.APPLICATION_JSON)
            .content(objectMapper.writeValueAsString(java.util.Map.of(
                "content", "An invited storyteller can add a family memory."))))
        .andExpect(status().isCreated());
    mockMvc.perform(post("/api/v1/books/" + bookId + "/invites")
            .header("X-Demo-User", firstEmail)
            .contentType(MediaType.APPLICATION_JSON)
            .content("{\"role\":\"READER\"}"))
        .andExpect(status().isForbidden());
    mockMvc.perform(post("/api/v1/invites/" + token + "/accept")
            .header("X-Demo-User", secondEmail))
        .andExpect(status().isNotFound());
    mockMvc.perform(get("/api/v1/books/" + bookId).header("X-Demo-User", secondEmail))
        .andExpect(status().isNotFound());
  }

  @Test
  void unsupportedMediaTypeReturns415() throws Exception {
    String bookId = createBook("文件类型测试");
    mockMvc
        .perform(
            multipart("/api/v1/books/" + bookId + "/assets")
                .file(new MockMultipartFile("file", "a.txt", "text/plain", "hello".getBytes()))
                .header("X-Demo-User", DevLiteSeed.DEMO_EMAIL))
        .andExpect(status().isUnsupportedMediaType())
        .andExpect(jsonPath("$.code").value("EB-41501"));
  }

  @Test
  void memberExportsPortableArchiveAndStrangerGetsNotFound() throws Exception {
    String bookId = createBook("档案导出测试");
    MvcResult storyResult = mockMvc
        .perform(
            post("/api/v1/books/" + bookId + "/stories")
                .header("X-Demo-User", DevLiteSeed.DEMO_EMAIL)
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(java.util.Map.of(
                    "content", "一九七六年的夏天，我在村口第一次看见火车，那天很热，铁轨亮得晃眼。"))))
        .andExpect(status().isCreated())
        .andReturn();
    String storyId = objectMapper.readTree(storyResult.getResponse().getContentAsString())
        .path("data").path("id").asText();

    mockMvc
        .perform(get("/api/v1/books/" + bookId + "/export")
            .header("X-Demo-User", DevLiteSeed.DEMO_EMAIL))
        .andExpect(status().isOk())
        .andExpect(header().string("Content-Disposition",
            org.hamcrest.Matchers.containsString("echobook-" + bookId + ".json")))
        .andExpect(jsonPath("$.formatVersion").value(1))
        .andExpect(jsonPath("$.exportedAt").isNotEmpty())
        .andExpect(jsonPath("$.book.title").value("档案导出测试"))
        .andExpect(jsonPath("$.stories.length()").value(1))
        .andExpect(jsonPath("$.stories[0].id").value(storyId))
        .andExpect(jsonPath("$.memories").isArray())
        .andExpect(jsonPath("$.draftsByStory").isMap());

    String stranger = "stranger-" + UUID.randomUUID() + "@example.com";
    users.save(new User(UUID.randomUUID().toString(), stranger, "陌生人", Instant.now()));
    mockMvc
        .perform(get("/api/v1/books/" + bookId + "/export").header("X-Demo-User", stranger))
        .andExpect(status().isNotFound());
  }

  @Test
  void memberDownloadsPortableBundleWithOriginalPhotosAndSafePaths() throws Exception {
    String bookId = createBook("可携带档案包测试");
    byte[] original = png(3, 2);
    uploadAsset(bookId, "../家庭/老照片.png", original);

    MvcResult result =
        mockMvc
            .perform(
                get("/api/v1/books/" + bookId + "/archive")
                    .header("X-Demo-User", DevLiteSeed.DEMO_EMAIL))
            .andExpect(status().isOk())
            .andExpect(header().string("Content-Type", "application/zip"))
            .andExpect(header().string(
                "Content-Disposition", org.hamcrest.Matchers.containsString(
                    "echobook-" + bookId + ".echobook")))
            .andReturn();

    Map<String, byte[]> entries = unzip(result.getResponse().getContentAsByteArray());
    assertThat(entries).containsKey("archive.json");
    JsonNode manifest =
        objectMapper.readTree(new String(entries.get("archive.json"), StandardCharsets.UTF_8));
    assertThat(manifest.path("formatVersion").asInt()).isEqualTo(2);
    assertThat(manifest.path("exportedAt").asText()).isNotBlank();
    assertThat(manifest.path("book").path("title").asText()).isEqualTo("可携带档案包测试");
    assertThat(manifest.path("stories").isArray()).isTrue();
    assertThat(manifest.path("memories").isArray()).isTrue();
    assertThat(manifest.path("draftsByStory").isObject()).isTrue();
    assertThat(manifest.path("assets").size()).isEqualTo(1);
    JsonNode photo = manifest.path("assets").get(0);
    assertThat(photo.path("filename").asText()).isEqualTo("老照片.png");
    assertThat(photo.path("mime").asText()).isEqualTo("image/png");
    assertThat(photo.path("sizeBytes").asLong()).isEqualTo(original.length);
    assertThat(photo.path("width").asInt()).isEqualTo(3);
    assertThat(photo.path("height").asInt()).isEqualTo(2);
    assertThat(photo.path("sha256").asText()).hasSize(64);
    assertThat(photo.path("storageKey").isMissingNode()).isTrue();
    assertThat(photo.path("uploaderId").isMissingNode()).isTrue();
    String photoPath = photo.path("path").asText();
    assertThat(photoPath).matches("photos/[0-9a-f-]+\\.png");
    assertThat(entries.keySet()).containsExactlyInAnyOrder("archive.json", photoPath);
    assertThat(entries.get(photoPath)).isEqualTo(original);
    String manifestText = new String(entries.get("archive.json"), StandardCharsets.UTF_8);
    assertThat(manifestText).doesNotContain("storageKey").doesNotContain("uploaderId");
  }

  @Test
  void portableBundleIsValidWithoutPhotos() throws Exception {
    String bookId = createBook("无照片档案包测试");

    byte[] archive =
        mockMvc
            .perform(
                get("/api/v1/books/" + bookId + "/archive")
                    .header("X-Demo-User", DevLiteSeed.DEMO_EMAIL))
            .andExpect(status().isOk())
            .andReturn()
            .getResponse()
            .getContentAsByteArray();

    Map<String, byte[]> entries = unzip(archive);
    assertThat(entries.keySet()).containsExactly("archive.json");
    JsonNode manifest =
        objectMapper.readTree(new String(entries.get("archive.json"), StandardCharsets.UTF_8));
    assertThat(manifest.path("formatVersion").asInt()).isEqualTo(2);
    assertThat(manifest.path("assets").isArray()).isTrue();
    assertThat(manifest.path("assets").size()).isZero();
  }

  @Test
  void portableBundleRejectsStrangerAndAnonymousWithoutLeakingData() throws Exception {
    String bookId = createBook("档案包权限测试");
    uploadAsset(bookId, "private.png", png(1, 1));
    String stranger = "archive-stranger-" + UUID.randomUUID() + "@example.com";
    users.save(new User(UUID.randomUUID().toString(), stranger, "陌生人", Instant.now()));

    MvcResult forbidden =
        mockMvc
            .perform(get("/api/v1/books/" + bookId + "/archive")
                .header("X-Demo-User", stranger))
            .andExpect(status().isNotFound())
            .andExpect(jsonPath("$.code").value("EB-40401"))
            .andReturn();
    assertThat(forbidden.getResponse().getContentType()).doesNotContain("zip");
    String forbiddenBody = forbidden.getResponse().getContentAsString();
    assertThat(forbiddenBody).doesNotContain("archive.json").doesNotContain("private.png");

    mockMvc
        .perform(get("/api/v1/books/" + bookId + "/archive"))
        .andExpect(status().isUnauthorized())
        .andExpect(jsonPath("$.data").doesNotExist());
  }

  @Test
  void retentionPurgeRemovesOnlyExpiredTrashedBooks() throws Exception {
    String expiredId = createBook("到期清除回收站测试");
    String activeId = createBook("仍在书架测试");
    mockMvc
        .perform(post("/api/v1/books/" + expiredId + ":trash")
            .header("X-Demo-User", DevLiteSeed.DEMO_EMAIL))
        .andExpect(status().isOk());
    jdbc.update(
        "UPDATE eb_book SET trashed_at = DATEADD('DAY', -31, CURRENT_TIMESTAMP) WHERE id = ?",
        expiredId);

    assertThat(lifecycle.purgeExpired()).isPositive();
    assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM eb_book WHERE id = ?", Integer.class, expiredId))
        .isZero();
    assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM eb_book WHERE id = ?", Integer.class, activeId))
        .isEqualTo(1);
    // 测试收尾，避免给其他用例留下额外书籍。
    mockMvc
        .perform(delete("/api/v1/books/" + activeId).header("X-Demo-User", DevLiteSeed.DEMO_EMAIL))
        .andExpect(status().isOk());
  }

  @Test
  void ownerTrashesRestoresAndTrashesBookAgainThroughHttp() throws Exception {
    String bookId = createBook("回收站集成测试");
    mockMvc
        .perform(
            post("/api/v1/books/" + bookId + "/stories")
                .header("X-Demo-User", DevLiteSeed.DEMO_EMAIL)
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(java.util.Map.of(
                    "content", "院子里的柿子树每年秋天都挂满果子，奶奶会把最红的留给我。"))))
        .andExpect(status().isCreated());

    mockMvc
        .perform(post("/api/v1/books/" + bookId + ":trash")
            .header("X-Demo-User", DevLiteSeed.DEMO_EMAIL))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.data.title").value("回收站集成测试"))
        .andExpect(jsonPath("$.data.trashedAt").isNotEmpty())
        .andExpect(jsonPath("$.data.purgeAt").isNotEmpty());

    mockMvc
        .perform(get("/api/v1/books/" + bookId).header("X-Demo-User", DevLiteSeed.DEMO_EMAIL))
        .andExpect(status().isNotFound());
    mockMvc
        .perform(get("/api/v1/books").header("X-Demo-User", DevLiteSeed.DEMO_EMAIL))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.data[?(@.id=='" + bookId + "')]").doesNotExist());
    mockMvc
        .perform(get("/api/v1/books/" + bookId + "/export")
            .header("X-Demo-User", DevLiteSeed.DEMO_EMAIL))
        .andExpect(status().isNotFound());
    mockMvc
        .perform(get("/api/v1/books/trash").header("X-Demo-User", DevLiteSeed.DEMO_EMAIL))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.data[?(@.id=='" + bookId + "')].title")
            .value(org.hamcrest.Matchers.hasItem("回收站集成测试")));

    mockMvc
        .perform(post("/api/v1/books/" + bookId + ":restore")
            .header("X-Demo-User", DevLiteSeed.DEMO_EMAIL))
        .andExpect(status().isOk());
    mockMvc
        .perform(get("/api/v1/books/" + bookId).header("X-Demo-User", DevLiteSeed.DEMO_EMAIL))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.data.title").value("回收站集成测试"))
        .andExpect(jsonPath("$.data.role").value("owner"));
    assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM eb_story WHERE book_id = ?", Integer.class, bookId))
        .isEqualTo(1);
    mockMvc
        .perform(get("/api/v1/books/trash").header("X-Demo-User", DevLiteSeed.DEMO_EMAIL))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.data[?(@.id=='" + bookId + "')]").doesNotExist());

    // 清理：再进回收站，随后由所有者永久清除。
    mockMvc
        .perform(post("/api/v1/books/" + bookId + ":trash")
            .header("X-Demo-User", DevLiteSeed.DEMO_EMAIL))
        .andExpect(status().isOk());
    mockMvc
        .perform(delete("/api/v1/books/" + bookId).header("X-Demo-User", DevLiteSeed.DEMO_EMAIL))
        .andExpect(status().isOk());
    assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM eb_book WHERE id = ?", Integer.class, bookId))
        .isZero();
  }

  @Test
  void ownerPermanentDeleteRemovesEveryBookRowAndUploadedFile() throws Exception {
    String bookId = createBook("永久删除集成测试");
    JsonNode asset = uploadAsset(bookId, "keep-me-not.png", png(2, 2));
    String assetUrl = asset.path("url").asText();

    mockMvc
        .perform(delete("/api/v1/books/" + bookId).header("X-Demo-User", DevLiteSeed.DEMO_EMAIL))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.code").value("0"));

    mockMvc
        .perform(get("/api/v1/books/" + bookId).header("X-Demo-User", DevLiteSeed.DEMO_EMAIL))
        .andExpect(status().isNotFound());
    mockMvc
        .perform(get(assetUrl).header("X-Demo-User", DevLiteSeed.DEMO_EMAIL))
        .andExpect(status().isNotFound());

    for (String table :
        new String[] {
          "eb_story_confirmation", "eb_outline_node", "eb_outline_version", "eb_draft", "eb_memory",
          "eb_conversation", "eb_asset", "eb_story", "eb_book_member"
        }) {
      Integer count =
          jdbc.queryForObject("SELECT COUNT(*) FROM " + table + " WHERE book_id = ?", Integer.class, bookId);
      assertThat(count).as(table).isZero();
    }
    assertThat(jdbc.queryForObject(
        "SELECT COUNT(*) FROM eb_draft_paragraph WHERE draft_id IN (SELECT id FROM eb_draft WHERE book_id = ?)",
        Integer.class, bookId)).isZero();
    assertThat(jdbc.queryForObject(
        "SELECT COUNT(*) FROM eb_message WHERE conversation_id IN (SELECT id FROM eb_conversation WHERE book_id = ?)",
        Integer.class, bookId)).isZero();
    assertThat(jdbc.queryForObject(
        "SELECT COUNT(*) FROM eb_book WHERE id = ?", Integer.class, bookId)).isZero();
  }

  private String createBook(String title) throws Exception {
    MvcResult result =
        mockMvc
            .perform(
                post("/api/v1/books")
                    .header("X-Demo-User", DevLiteSeed.DEMO_EMAIL)
                    .contentType(MediaType.APPLICATION_JSON)
                    .content(objectMapper.writeValueAsString(java.util.Map.of("title", title))))
            .andExpect(status().isCreated())
            .andReturn();
    return objectMapper
        .readTree(result.getResponse().getContentAsString())
        .path("data")
        .path("id")
        .asText();
  }

  private JsonNode uploadAsset(String bookId, String filename, byte[] png) throws Exception {
    MvcResult result =
        mockMvc
            .perform(
                multipart("/api/v1/books/" + bookId + "/assets")
                    .file(new MockMultipartFile("file", filename, "image/png", png))
                    .header("X-Demo-User", DevLiteSeed.DEMO_EMAIL))
            .andExpect(status().isCreated())
            .andReturn();
    return objectMapper.readTree(result.getResponse().getContentAsString()).path("data");
  }

  private static byte[] png(int width, int height) throws Exception {
    BufferedImage image = new BufferedImage(width, height, BufferedImage.TYPE_INT_RGB);
    ByteArrayOutputStream out = new ByteArrayOutputStream();
    ImageIO.write(image, "png", out);
    return out.toByteArray();
  }

  private static Map<String, byte[]> unzip(byte[] archive) throws Exception {
    Map<String, byte[]> entries = new LinkedHashMap<>();
    try (ZipInputStream zip =
        new ZipInputStream(new ByteArrayInputStream(archive), StandardCharsets.UTF_8)) {
      for (ZipEntry entry = zip.getNextEntry(); entry != null; entry = zip.getNextEntry()) {
        assertThat(entry.isDirectory()).isFalse();
        assertThat(entry.getName()).doesNotStartWith("/").doesNotContain("..").doesNotContain("\\");
        byte[] previous = entries.put(entry.getName(), zip.readAllBytes());
        assertThat(previous).as("duplicate ZIP entry " + entry.getName()).isNull();
      }
    }
    return entries;
  }
}
