package io.r0ad.echobook.presentation.api;

import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import io.r0ad.echobook.application.share.ShareLinkService;
import io.r0ad.echobook.common.BusinessException;
import io.r0ad.echobook.common.ErrorCode;
import io.r0ad.echobook.domain.share.SharedDraft;
import io.r0ad.echobook.domain.user.User;
import io.r0ad.echobook.presentation.web.CurrentUserResolver;
import io.r0ad.echobook.presentation.web.GlobalExceptionHandler;
import jakarta.servlet.http.HttpServletRequest;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

class ShareLinkControllerTest {
  private ShareLinkService shares;
  private MockMvc mockMvc;

  @BeforeEach
  void setUp() {
    shares = mock(ShareLinkService.class);
    CurrentUserResolver currentUser = mock(CurrentUserResolver.class);
    when(currentUser.resolve(any(HttpServletRequest.class)))
        .thenReturn(new User("writer", "writer@example.test", "写作者", Instant.parse("2026-01-01T00:00:00Z")));
    mockMvc = MockMvcBuilders.standaloneSetup(new ShareLinkController(shares, currentUser))
        .setControllerAdvice(new GlobalExceptionHandler())
        .build();
  }

  @Test
  void writesShareLinkResponseForDraft() throws Exception {
    when(shares.create("writer", "book-1", "draft-1")).thenReturn(
        new ShareLinkService.Created("share-1", "/s/plain-token", Instant.parse("2026-12-23T00:00:00Z")));

    mockMvc.perform(post("/api/v1/books/book-1/drafts/draft-1/share-links"))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.data.id").value("share-1"))
        .andExpect(jsonPath("$.data.url").value("/s/plain-token"))
        .andExpect(jsonPath("$.data.expiresAt").value("2026-12-23T00:00:00Z"));
  }

  @Test
  void revokesShareLinkForCurrentUser() throws Exception {
    mockMvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders
            .delete("/api/v1/books/book-1/share-links/share-1"))
        .andExpect(status().isOk());
    org.mockito.Mockito.verify(shares).revoke("writer", "book-1", "share-1");
  }

  @Test
  void listsShareLinksWithoutTokenMaterial() throws Exception {
    when(shares.list("writer", "book-1")).thenReturn(java.util.List.of(
        new io.r0ad.echobook.domain.share.ShareLinkSummary(
            "share-1", "draft-1", "第一稿", Instant.parse("2026-12-16T00:00:00Z"),
            Instant.parse("2026-12-23T00:00:00Z"), null)));

    mockMvc.perform(get("/api/v1/books/book-1/share-links"))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.data[0].id").value("share-1"))
        .andExpect(jsonPath("$.data[0].draftTitle").value("第一稿"))
        .andExpect(jsonPath("$.data[0].tokenHash").doesNotExist());
  }

  @Test
  void rendersReadOnlyHtmlAndEscapesUserContent() throws Exception {
    when(shares.read("token-1")).thenReturn(new SharedDraft(
        "<script>alert(1)</script>", "A & B", List.of("第一段", "<img src=x onerror=alert(2)>")));

    mockMvc.perform(get("/s/token-1"))
        .andExpect(status().isOk())
        .andExpect(content().contentType(new MediaType(MediaType.TEXT_HTML, StandardCharsets.UTF_8)))
        .andExpect(content().string(containsString("&lt;script&gt;alert(1)&lt;/script&gt;")))
        .andExpect(content().string(containsString("A &amp; B")))
        .andExpect(content().string(containsString("&lt;img src=x onerror=alert(2)&gt;")))
        .andExpect(content().string(not(containsString("<script>alert(1)</script>"))))
        .andExpect(content().string(not(containsString("<img src=x"))));
  }

  @Test
  void unknownOrExpiredTokenReturnsHtml404() throws Exception {
    when(shares.read("gone")).thenThrow(
        new BusinessException(ErrorCode.NOT_FOUND, "分享链接不存在或已过期"));

    mockMvc.perform(get("/s/gone"))
        .andExpect(status().isNotFound())
        .andExpect(content().contentType(new MediaType(MediaType.TEXT_HTML, StandardCharsets.UTF_8)))
        .andExpect(content().string(containsString("这份分享已失效")));
  }
}
