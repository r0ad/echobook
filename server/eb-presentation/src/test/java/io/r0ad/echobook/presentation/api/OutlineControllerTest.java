package io.r0ad.echobook.presentation.api;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import io.r0ad.echobook.application.outline.OutlineService;
import io.r0ad.echobook.common.BusinessException;
import io.r0ad.echobook.common.ErrorCode;
import io.r0ad.echobook.domain.outline.Outline;
import io.r0ad.echobook.domain.outline.OutlineNode;
import io.r0ad.echobook.domain.outline.OutlineTheme;
import io.r0ad.echobook.domain.user.User;
import io.r0ad.echobook.presentation.web.CurrentUserResolver;
import io.r0ad.echobook.presentation.web.GlobalExceptionHandler;
import java.time.Instant;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.validation.beanvalidation.LocalValidatorFactoryBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

class OutlineControllerTest {

  private static final Instant NOW = Instant.parse("2026-11-25T07:00:00Z");

  private OutlineService service;
  private CurrentUserResolver currentUser;
  private MockMvc mockMvc;

  @BeforeEach
  void setUp() {
    service = mock(OutlineService.class);
    currentUser = mock(CurrentUserResolver.class);
    var controller = new OutlineController(service, currentUser);
    LocalValidatorFactoryBean validator = new LocalValidatorFactoryBean();
    validator.afterPropertiesSet();
    mockMvc = MockMvcBuilders.standaloneSetup(controller)
        .setControllerAdvice(new GlobalExceptionHandler())
        .setValidator(validator)
        .build();
    when(currentUser.resolve(any())).thenReturn(new User("u1", "demo@echobook.local", "演示用户", NOW));
  }

  @Test
  void generateReturnsOutline() throws Exception {
    when(service.generate("u1", "b1")).thenReturn(outline(1));

    mockMvc.perform(post("/api/v1/books/b1/outline:generate"))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.code").value("0"))
        .andExpect(jsonPath("$.data.version").value(1))
        .andExpect(jsonPath("$.data.totalStories").value(1))
        .andExpect(jsonPath("$.data.chapters[0].theme").value("childhood"))
        .andExpect(jsonPath("$.data.chapters[0].title").value("童年"))
        .andExpect(jsonPath("$.data.chapters[0].count").value(1))
        .andExpect(jsonPath("$.data.gaps.length()").value(11));
  }

  @Test
  void getPassesVersion() throws Exception {
    when(service.get("u1", "b1", 2)).thenReturn(outline(2));

    mockMvc.perform(get("/api/v1/books/b1/outline").param("version", "2"))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.data.version").value(2));
  }

  @Test
  void nonMemberGetsNotFound() throws Exception {
    when(service.generate(eq("u1"), eq("b1")))
        .thenThrow(new BusinessException(ErrorCode.NOT_FOUND, "书不存在"));

    mockMvc.perform(post("/api/v1/books/b1/outline:generate"))
        .andExpect(status().isNotFound())
        .andExpect(jsonPath("$.code").value("EB-40401"));
  }

  @Test
  void unknownUserGetsUnauthenticated() throws Exception {
    when(currentUser.resolve(any()))
        .thenThrow(new BusinessException(ErrorCode.UNAUTHENTICATED, "用户不存在"));

    mockMvc.perform(get("/api/v1/books/b1/outline"))
        .andExpect(status().isUnauthorized())
        .andExpect(jsonPath("$.code").value("EB-40101"));
  }

  @Test
  void reviseSubmitsBaseVersionAndStoryLayout() throws Exception {
    when(service.revise(eq("u1"), eq("b1"), eq(1), anyList())).thenReturn(outline(2));

    mockMvc.perform(put("/api/v1/books/b1/outline")
            .contentType(MediaType.APPLICATION_JSON)
            .content("""
                {"baseVersion":1,"chapters":[
                  {"theme":"childhood","title":"田埂上的童年","storyIds":["s1"]}
                ]}
                """))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.data.version").value(2));

    verify(service).revise("u1", "b1", 1, List.of(
        new OutlineService.ChapterEdit(OutlineTheme.CHILDHOOD, "田埂上的童年", List.of("s1"))));
  }

  @Test
  void staleRevisionGetsConflict() throws Exception {
    when(service.revise(eq("u1"), eq("b1"), eq(1), anyList()))
        .thenThrow(new BusinessException(ErrorCode.OUTLINE_VERSION_CONFLICT, "目录已有更新版本，请重新载入"));

    mockMvc.perform(put("/api/v1/books/b1/outline")
            .contentType(MediaType.APPLICATION_JSON)
            .content("""
                {"baseVersion":1,"chapters":[
                  {"theme":"childhood","title":"过期草稿","storyIds":["s1"]}
                ]}
                """))
        .andExpect(status().isConflict())
        .andExpect(jsonPath("$.code").value("EB-40904"));
  }

  private Outline outline(int version) {
    var chapter = OutlineNode.chapter("b1", version, OutlineTheme.CHILDHOOD, 1, NOW);
    var story = OutlineNode.story("b1", version, chapter.id(), "s1", 1, NOW);
    return new Outline("b1", version, List.of(chapter, story), NOW);
  }
}
