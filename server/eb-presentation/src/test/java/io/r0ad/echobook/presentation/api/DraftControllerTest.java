package io.r0ad.echobook.presentation.api;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import io.r0ad.echobook.application.draft.DraftService;
import io.r0ad.echobook.common.BusinessException;
import io.r0ad.echobook.common.ErrorCode;
import io.r0ad.echobook.domain.draft.Draft;
import io.r0ad.echobook.domain.draft.DraftParagraph;
import io.r0ad.echobook.domain.draft.DraftStatus;
import io.r0ad.echobook.domain.draft.DraftWithParagraphs;
import io.r0ad.echobook.domain.user.User;
import io.r0ad.echobook.presentation.web.CurrentUserResolver;
import io.r0ad.echobook.presentation.web.GlobalExceptionHandler;
import java.time.Instant;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.validation.beanvalidation.LocalValidatorFactoryBean;

class DraftControllerTest {

  private static final Instant NOW = Instant.parse("2026-11-25T06:00:00Z");

  private DraftService service;
  private CurrentUserResolver currentUser;
  private MockMvc mockMvc;
  private DraftWithParagraphs draft;

  @BeforeEach
  void setUp() {
    service = mock(DraftService.class);
    currentUser = mock(CurrentUserResolver.class);
    when(currentUser.resolve(any()))
        .thenReturn(new User("u1", "demo@echobook.local", "演示用户", NOW));
    mockMvc =
        MockMvcBuilders.standaloneSetup(new DraftController(service, currentUser))
            .setControllerAdvice(new GlobalExceptionHandler())
            .setValidator(new LocalValidatorFactoryBean())
            .build();
    draft = new DraftWithParagraphs(
        new Draft("d1", "b1", "s1", 1, "父亲带我去城南电影院", DraftStatus.DRAFT, "stub", NOW),
        List.of(
            DraftParagraph.of(
                "p1", "d1", 1, "小时候，跟着父亲去城南电影院。", "跟着父亲去城南电影院", false, NOW)));
  }

  @Test
  void generatesDraft() throws Exception {
    when(service.generate(eq("u1"), eq("s1"))).thenReturn(draft);

    mockMvc.perform(post("/api/v1/stories/s1:generate-draft"))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.code").value("0"))
        .andExpect(jsonPath("$.data.id").value("d1"))
        .andExpect(jsonPath("$.data.version").value(1))
        .andExpect(jsonPath("$.data.paragraphs[0].sourceQuote").value("跟着父亲去城南电影院"));
  }

  @Test
  void getsDraft() throws Exception {
    when(service.get(eq("u1"), eq("d1"))).thenReturn(draft);

    mockMvc.perform(get("/api/v1/drafts/d1"))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.data.title").value("父亲带我去城南电影院"))
        .andExpect(jsonPath("$.data.status").value("DRAFT"));
  }

  @Test
  void listsVersions() throws Exception {
    when(service.listVersions(eq("u1"), eq("s1"))).thenReturn(List.of(draft.draft()));

    mockMvc.perform(get("/api/v1/stories/s1/drafts"))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.data[0].id").value("d1"))
        .andExpect(jsonPath("$.data[0].version").value(1));
  }

  @Test
  void nonMemberGetsNotFound() throws Exception {
    when(service.generate(eq("u1"), eq("s1")))
        .thenThrow(new BusinessException(ErrorCode.NOT_FOUND, "书不存在"));

    mockMvc.perform(post("/api/v1/stories/s1:generate-draft"))
        .andExpect(status().isNotFound())
        .andExpect(jsonPath("$.code").value("EB-40401"));
  }
}
