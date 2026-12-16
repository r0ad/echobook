package io.r0ad.echobook.bootstrap;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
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
import java.io.ByteArrayOutputStream;
import java.time.Instant;
import java.util.UUID;
import javax.imageio.ImageIO;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockMultipartFile;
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
}
