package io.r0ad.echobook.presentation.api;

import static org.hamcrest.Matchers.nullValue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import io.r0ad.echobook.application.draft.FinalSelectionService;
import io.r0ad.echobook.common.BusinessException;
import io.r0ad.echobook.common.ErrorCode;
import io.r0ad.echobook.domain.draft.FinalSource;
import io.r0ad.echobook.domain.draft.FinalStatus;
import io.r0ad.echobook.domain.draft.StoryConfirmation;
import io.r0ad.echobook.domain.user.User;
import io.r0ad.echobook.presentation.web.CurrentUserResolver;
import io.r0ad.echobook.presentation.web.GlobalExceptionHandler;
import java.time.Instant;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

class FinalControllerTest {

  private static final Instant NOW = Instant.parse("2026-12-15T04:00:00Z");

  private FinalSelectionService finals;
  private CurrentUserResolver currentUser;
  private MockMvc mockMvc;

  @BeforeEach
  void setUp() {
    finals = mock(FinalSelectionService.class);
    currentUser = mock(CurrentUserResolver.class);
    when(currentUser.resolve(any()))
        .thenReturn(new User("u1", "demo@echobook.local", "演示用户", NOW));
    mockMvc =
        MockMvcBuilders.standaloneSetup(new FinalController(finals, currentUser))
            .setControllerAdvice(new GlobalExceptionHandler())
            .build();
  }

  @Test
  void confirmsDraftAndReturnsFullStatusView() throws Exception {
    FinalStatus confirmed =
        new FinalStatus("s1", true, FinalSource.DRAFT, "d1", 2, 3, "u1", NOW);
    when(finals.confirm(eq("u1"), eq("b1"), eq("s1"), eq("DRAFT"), eq(" d1 ")))
        .thenReturn(confirmed);

    mockMvc
        .perform(confirmRequest("{\"source\":\"DRAFT\",\"draftId\":\" d1 \"}"))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.code").value("0"))
        .andExpect(jsonPath("$.data.storyId").value("s1"))
        .andExpect(jsonPath("$.data.confirmed").value(true))
        .andExpect(jsonPath("$.data.source").value("DRAFT"))
        .andExpect(jsonPath("$.data.draftId").value("d1"))
        .andExpect(jsonPath("$.data.draftVersion").value(2))
        .andExpect(jsonPath("$.data.revision").value(3))
        .andExpect(jsonPath("$.data.confirmedBy").value("u1"))
        .andExpect(jsonPath("$.data.confirmedAt").value(NOW.toString()));
  }

  @Test
  void confirmsOriginalWithBlankDraftIdNormalizedToNull() throws Exception {
    FinalStatus confirmed =
        new FinalStatus("s1", true, FinalSource.ORIGINAL, null, null, 2, "u1", NOW);
    when(finals.confirm(eq("u1"), eq("b1"), eq("s1"), eq("ORIGINAL"), eq("   ")))
        .thenReturn(confirmed);

    mockMvc
        .perform(confirmRequest("{\"source\":\"ORIGINAL\",\"draftId\":\"   \"}"))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.data.storyId").value("s1"))
        .andExpect(jsonPath("$.data.confirmed").value(true))
        .andExpect(jsonPath("$.data.source").value("ORIGINAL"))
        .andExpect(jsonPath("$.data.draftId").value(nullValue()))
        .andExpect(jsonPath("$.data.draftVersion").value(nullValue()))
        .andExpect(jsonPath("$.data.revision").value(2))
        .andExpect(jsonPath("$.data.confirmedBy").value("u1"))
        .andExpect(jsonPath("$.data.confirmedAt").value(NOW.toString()));
  }

  @Test
  void repeatingSameConfirmationReturnsSameRevisionWithoutControllerSideIncrement() throws Exception {
    FinalStatus confirmed =
        new FinalStatus("s1", true, FinalSource.DRAFT, "d1", 1, 1, "u1", NOW);
    when(finals.confirm(eq("u1"), eq("b1"), eq("s1"), eq("DRAFT"), eq("d1")))
        .thenReturn(confirmed);

    for (int attempt = 0; attempt < 2; attempt++) {
      mockMvc
          .perform(confirmRequest("{\"source\":\"DRAFT\",\"draftId\":\"d1\"}"))
          .andExpect(status().isOk())
          .andExpect(jsonPath("$.data.revision").value(1))
          .andExpect(jsonPath("$.data.confirmed").value(true));
    }
    verify(finals, times(2))
        .confirm(eq("u1"), eq("b1"), eq("s1"), eq("DRAFT"), eq("d1"));
  }

  @Test
  void listsFinalStatusesIncludingConfirmedOriginalUnconfirmedAndUnavailable() throws Exception {
    FinalStatus draft =
        new FinalStatus("s1", true, FinalSource.DRAFT, "d1", 2, 3, "u1", NOW);
    FinalStatus original =
        new FinalStatus("s2", true, FinalSource.ORIGINAL, null, null, 1, "u1", NOW.minusSeconds(60));
    FinalStatus unconfirmed = FinalStatus.unconfirmed("s3");
    StoryConfirmation revoked =
        new StoryConfirmation(
            "c-bad", "b1", "s4", 2, FinalSource.DRAFT, "gone", "u1", NOW.minusSeconds(30));
    FinalStatus unavailable = FinalStatus.unavailableDraft("s4", "gone", revoked);
    when(finals.list(eq("u1"), eq("b1")))
        .thenReturn(List.of(draft, original, unconfirmed, unavailable));

    mockMvc
        .perform(get("/api/v1/books/b1/finals"))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.code").value("0"))
        .andExpect(jsonPath("$.data.length()").value(4))
        .andExpect(jsonPath("$.data[0].storyId").value("s1"))
        .andExpect(jsonPath("$.data[0].confirmed").value(true))
        .andExpect(jsonPath("$.data[0].source").value("DRAFT"))
        .andExpect(jsonPath("$.data[0].draftId").value("d1"))
        .andExpect(jsonPath("$.data[0].draftVersion").value(2))
        .andExpect(jsonPath("$.data[0].revision").value(3))
        .andExpect(jsonPath("$.data[0].confirmedBy").value("u1"))
        .andExpect(jsonPath("$.data[0].confirmedAt").value(NOW.toString()))
        .andExpect(jsonPath("$.data[1].storyId").value("s2"))
        .andExpect(jsonPath("$.data[1].confirmed").value(true))
        .andExpect(jsonPath("$.data[1].source").value("ORIGINAL"))
        .andExpect(jsonPath("$.data[1].draftId").value(nullValue()))
        .andExpect(jsonPath("$.data[1].draftVersion").value(nullValue()))
        .andExpect(jsonPath("$.data[1].revision").value(1))
        .andExpect(jsonPath("$.data[2].storyId").value("s3"))
        .andExpect(jsonPath("$.data[2].confirmed").value(false))
        .andExpect(jsonPath("$.data[2].source").value(nullValue()))
        .andExpect(jsonPath("$.data[2].draftId").value(nullValue()))
        .andExpect(jsonPath("$.data[2].draftVersion").value(nullValue()))
        .andExpect(jsonPath("$.data[2].revision").value(0))
        .andExpect(jsonPath("$.data[2].confirmedBy").value(nullValue()))
        .andExpect(jsonPath("$.data[2].confirmedAt").value(nullValue()))
        .andExpect(jsonPath("$.data[3].storyId").value("s4"))
        .andExpect(jsonPath("$.data[3].confirmed").value(false))
        .andExpect(jsonPath("$.data[3].source").value("DRAFT"))
        .andExpect(jsonPath("$.data[3].draftId").value("gone"))
        .andExpect(jsonPath("$.data[3].draftVersion").value(nullValue()))
        .andExpect(jsonPath("$.data[3].revision").value(2))
        .andExpect(jsonPath("$.data[3].confirmedBy").value("u1"))
        .andExpect(
            jsonPath("$.data[3].confirmedAt").value(NOW.minusSeconds(30).toString()));
  }

  @Test
  void confirmsMapsNonMemberOrUnknownResourceToNotFound() throws Exception {
    when(finals.confirm(eq("u1"), eq("b1"), eq("s1"), eq("DRAFT"), eq("d1")))
        .thenThrow(new BusinessException(ErrorCode.NOT_FOUND, "成稿不存在"));

    mockMvc
        .perform(confirmRequest("{\"source\":\"DRAFT\",\"draftId\":\"d1\"}"))
        .andExpect(status().isNotFound())
        .andExpect(jsonPath("$.code").value("EB-40401"));
  }

  @Test
  void listsMapsNonMemberOrUnknownBookToNotFound() throws Exception {
    when(finals.list(eq("u1"), eq("b1")))
        .thenThrow(new BusinessException(ErrorCode.NOT_FOUND, "书不存在"));

    mockMvc
        .perform(get("/api/v1/books/b1/finals"))
        .andExpect(status().isNotFound())
        .andExpect(jsonPath("$.code").value("EB-40401"));
  }

  @Test
  void delegatesMalformedBodiesToServiceForAuthorizationBeforeValidation() throws Exception {
    List<String> invalidBodies =
        List.of(
            "{}",
            "{\"source\":null}",
            "{\"source\":\"\"}",
            "{\"source\":\"   \"}",
            "{\"source\":\"draft\",\"draftId\":\"d1\"}",
            "{\"source\":\"UNKNOWN\"}",
            "{\"source\":\"DRAFT\"}",
            "{\"source\":\"DRAFT\",\"draftId\":null}",
            "{\"source\":\"DRAFT\",\"draftId\":\"   \"}",
            "{\"source\":\"ORIGINAL\",\"draftId\":\"d1\"}");
    when(finals.confirm(eq("u1"), eq("b1"), eq("s1"), any(), any()))
        .thenThrow(new BusinessException(ErrorCode.VALIDATION_FAILED, "确认方式不能为空"));

    for (String body : invalidBodies) {
      mockMvc
          .perform(confirmRequest(body))
          .andExpect(status().isBadRequest())
          .andExpect(jsonPath("$.code").value("EB-40001"));
    }
    mockMvc
        .perform(put("/api/v1/books/b1/stories/s1/final").contentType(MediaType.APPLICATION_JSON))
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.code").value("EB-40001"));
    verify(finals, times(invalidBodies.size() + 1))
        .confirm(eq("u1"), eq("b1"), eq("s1"), any(), any());
  }

  @Test
  void unknownSourceReachesServiceSoNonMemberStillGetsNotFound() throws Exception {
    when(finals.confirm("u1", "b1", "s1", "NOT_A_SOURCE", "foreign-draft"))
        .thenThrow(new BusinessException(ErrorCode.NOT_FOUND, "书不存在"));

    mockMvc
        .perform(confirmRequest("{\"source\":\"NOT_A_SOURCE\",\"draftId\":\"foreign-draft\"}"))
        .andExpect(status().isNotFound())
        .andExpect(jsonPath("$.code").value("EB-40401"));
    verify(finals).confirm("u1", "b1", "s1", "NOT_A_SOURCE", "foreign-draft");
  }

  @Test
  void confirmRequiresAuthenticatedUserBeforeCallingService() throws Exception {
    when(currentUser.resolve(any())).thenThrow(new BusinessException(ErrorCode.TOKEN_INVALID));

    mockMvc
        .perform(confirmRequest("{\"source\":\"ORIGINAL\"}"))
        .andExpect(status().isUnauthorized())
        .andExpect(jsonPath("$.code").value("EB-40102"));
    verifyNoInteractions(finals);
  }

  @Test
  void listRequiresAuthenticatedUserBeforeCallingService() throws Exception {
    when(currentUser.resolve(any())).thenThrow(new BusinessException(ErrorCode.TOKEN_INVALID));

    mockMvc
        .perform(get("/api/v1/books/b1/finals"))
        .andExpect(status().isUnauthorized())
        .andExpect(jsonPath("$.code").value("EB-40102"));
    verifyNoInteractions(finals);
  }

  private static org.springframework.test.web.servlet.RequestBuilder confirmRequest(String body) {
    return put("/api/v1/books/b1/stories/s1/final")
        .contentType(MediaType.APPLICATION_JSON)
        .content(body);
  }
}
