package io.r0ad.echobook.presentation.api;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import io.r0ad.echobook.application.render.PreviewResult;
import io.r0ad.echobook.application.render.PreviewService;
import io.r0ad.echobook.common.BusinessException;
import io.r0ad.echobook.common.ErrorCode;
import io.r0ad.echobook.domain.user.User;
import io.r0ad.echobook.presentation.web.CurrentUserResolver;
import io.r0ad.echobook.presentation.web.GlobalExceptionHandler;
import jakarta.servlet.http.HttpServletRequest;
import java.time.Instant;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

class PreviewControllerTest {

  private PreviewService previews;
  private CurrentUserResolver currentUser;
  private MockMvc mockMvc;

  @BeforeEach
  void setUp() {
    previews = mock(PreviewService.class);
    currentUser = mock(CurrentUserResolver.class);
    when(currentUser.resolve(any(HttpServletRequest.class))).thenReturn(
        new User("u-1", "demo@echobook.local", "演示用户", Instant.parse("2026-11-25T00:00:00Z")));
    mockMvc = MockMvcBuilders
        .standaloneSetup(new PreviewController(previews, currentUser))
        .setControllerAdvice(new GlobalExceptionHandler())
        .build();
  }

  @Test
  void returnsPdfWithHeaders() throws Exception {
    byte[] pdf = "%PDF-1.7 preview".getBytes(java.nio.charset.StandardCharsets.US_ASCII);
    when(previews.render(eq("u-1"), eq("b-1"))).thenReturn(new PreviewResult(pdf, 5));

    mockMvc.perform(post("/api/v1/books/b-1:render-preview"))
        .andExpect(status().isOk())
        .andExpect(content().contentType(MediaType.APPLICATION_PDF))
        .andExpect(header().string("X-Preview-Pages", "5"))
        .andExpect(header().string("X-Preview-Unoutlined-Stories", "0"))
        .andExpect(header().string("Content-Disposition",
            "attachment; filename=\"preview-b-1.pdf\""))
        .andExpect(content().bytes(pdf));
  }

  @Test
  void reportsStoriesThatWereAppendedOutsideTheOutline() throws Exception {
    byte[] pdf = "%PDF-1.7 preview".getBytes(java.nio.charset.StandardCharsets.US_ASCII);
    when(previews.render(eq("u-1"), eq("b-1"))).thenReturn(new PreviewResult(pdf, 7, 2));

    mockMvc.perform(post("/api/v1/books/b-1:render-preview"))
        .andExpect(status().isOk())
        .andExpect(header().string("X-Preview-Pages", "7"))
        .andExpect(header().string("X-Preview-Unoutlined-Stories", "2"))
        .andExpect(content().bytes(pdf));
  }

  @Test
  void requiresOutline() throws Exception {
    when(previews.render(eq("u-1"), eq("b-1")))
        .thenThrow(new BusinessException(
            ErrorCode.PREVIEW_REQUIRES_OUTLINE, "先生成目录，再预览"));

    mockMvc.perform(post("/api/v1/books/b-1:render-preview"))
        .andExpect(status().isNotFound())
        .andExpect(jsonPath("$.code").value("EB-40402"));
  }

  @Test
  void hidesNonMember() throws Exception {
    when(previews.render(eq("u-1"), eq("b-9")))
        .thenThrow(new BusinessException(ErrorCode.NOT_FOUND, "书不存在"));

    mockMvc.perform(post("/api/v1/books/b-9:render-preview"))
        .andExpect(status().isNotFound())
        .andExpect(jsonPath("$.code").value("EB-40401"));
  }

  @Test
  void rejectsUnknownUser() throws Exception {
    when(currentUser.resolve(any(HttpServletRequest.class)))
        .thenThrow(new BusinessException(ErrorCode.UNAUTHENTICATED, "用户不存在"));

    mockMvc.perform(post("/api/v1/books/b-1:render-preview"))
        .andExpect(status().isUnauthorized())
        .andExpect(jsonPath("$.code").value("EB-40101"));
  }
}
