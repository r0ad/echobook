package io.r0ad.echobook.presentation.api;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.ArgumentMatchers.nullable;
import static org.mockito.Mockito.doReturn;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import io.r0ad.echobook.application.draft.ParagraphRevision;
import io.r0ad.echobook.application.draft.DraftService;
import io.r0ad.echobook.common.BusinessException;
import io.r0ad.echobook.common.ErrorCode;
import io.r0ad.echobook.domain.draft.Draft;
import io.r0ad.echobook.domain.draft.DraftFact;
import io.r0ad.echobook.domain.draft.DraftParagraph;
import io.r0ad.echobook.domain.draft.DraftStatus;
import io.r0ad.echobook.domain.draft.DraftWithParagraphs;
import io.r0ad.echobook.domain.draft.FactResolution;
import io.r0ad.echobook.domain.draft.FactStatus;
import io.r0ad.echobook.domain.draft.FactType;
import io.r0ad.echobook.domain.draft.VerificationStatus;
import io.r0ad.echobook.domain.user.User;
import io.r0ad.echobook.presentation.web.CurrentUserResolver;
import io.r0ad.echobook.presentation.web.GlobalExceptionHandler;
import java.time.Instant;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.http.MediaType;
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
    doReturn(new User("u1", "demo@echobook.local", "演示用户", NOW))
        .when(currentUser)
        .resolve(any());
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

  @Test
  void revisesDraftAndReturnsNewVersion() throws Exception {
    DraftWithParagraphs revised =
        new DraftWithParagraphs(
            new Draft("d2", "b1", "s1", 2, "新标题", DraftStatus.DRAFT, "manual", NOW),
            List.of(
                DraftParagraph.of(
                    "p2",
                    "d2",
                    1,
                    "我改写的正文。[待确认]",
                    "跟着父亲去城南电影院",
                    true,
                    NOW)));
    when(service.revise(eq("u1"), eq("b1"), eq("d1"), eq(1), eq(" 新标题 "), any()))
        .thenReturn(revised);

    mockMvc
        .perform(
            post("/api/v1/books/b1/drafts/d1:revise")
                .contentType(MediaType.APPLICATION_JSON)
                .content(
                    """
                    {"baseVersion":1,"title":" 新标题 ","paragraphs":[
                      {"text":"我改写的正文。","sourceQuote":"跟着父亲去城南电影院"}
                    ]}
                    """))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.code").value("0"))
        .andExpect(jsonPath("$.data.id").value("d2"))
        .andExpect(jsonPath("$.data.storyId").value("s1"))
        .andExpect(jsonPath("$.data.version").value(2))
        .andExpect(jsonPath("$.data.title").value("新标题"))
        .andExpect(jsonPath("$.data.status").value("DRAFT"))
        .andExpect(jsonPath("$.data.generatedBy").value("manual"))
        .andExpect(jsonPath("$.data.paragraphs[0].orderNo").value(1))
        .andExpect(jsonPath("$.data.paragraphs[0].text").value("我改写的正文。[待确认]"))
        .andExpect(jsonPath("$.data.paragraphs[0].needsConfirmation").value(true))
        .andExpect(
            jsonPath("$.data.paragraphs[0].sourceQuote").value("跟着父亲去城南电影院"));

    @SuppressWarnings("unchecked")
    ArgumentCaptor<List<ParagraphRevision>> paragraphsCaptor =
        ArgumentCaptor.forClass(List.class);
    verify(service)
        .revise(eq("u1"), eq("b1"), eq("d1"), eq(1), eq(" 新标题 "), paragraphsCaptor.capture());
    org.assertj.core.api.Assertions.assertThat(paragraphsCaptor.getValue())
        .containsExactly(new ParagraphRevision("我改写的正文。", "跟着父亲去城南电影院"));
  }

  @Test
  void reviseMapsStaleBaseVersionToConflict() throws Exception {
    when(service.revise(eq("u1"), eq("b1"), eq("d1"), eq(1), any(), any()))
        .thenThrow(
            new BusinessException(
                ErrorCode.DRAFT_VERSION_CONFLICT, "成稿已有更新版本，请重新载入"));

    mockMvc
        .perform(reviseRequest("1"))
        .andExpect(status().isConflict())
        .andExpect(jsonPath("$.code").value("EB-40902"));
  }

  @Test
  void reviseMapsInvalidParagraphToValidationError() throws Exception {
    when(service.revise(eq("u1"), eq("b1"), eq("d1"), eq(1), any(), any()))
        .thenThrow(new BusinessException(ErrorCode.VALIDATION_FAILED, "第 1 段出处必须逐字来自讲述原文"));

    mockMvc
        .perform(reviseRequest("1"))
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.code").value("EB-40001"));
  }

  @Test
  void reviseMapsNonMemberToNotFound() throws Exception {
    when(service.revise(eq("u1"), eq("b1"), eq("d1"), eq(1), any(), any()))
        .thenThrow(new BusinessException(ErrorCode.NOT_FOUND, "成稿不存在"));

    mockMvc
        .perform(reviseRequest("1"))
        .andExpect(status().isNotFound())
        .andExpect(jsonPath("$.code").value("EB-40401"));
  }

  @Test
  void reviseDelegatesMissingBaseVersionToServiceForAuthorizationBeforeValidation()
      throws Exception {
    when(service.revise(
            eq("u1"), eq("b1"), eq("d1"), isNull(), nullable(String.class), any()))
        .thenThrow(new BusinessException(ErrorCode.VALIDATION_FAILED, "基准版本不能为空"));

    mockMvc
        .perform(
            post("/api/v1/books/b1/drafts/d1:revise")
                .contentType(MediaType.APPLICATION_JSON)
                .content(
                    """
                    {"title":"新标题","paragraphs":[
                      {"text":"我改写的正文。","sourceQuote":"跟着父亲去城南电影院"}
                    ]}
                    """))
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.code").value("EB-40001"));
    mockMvc
        .perform(post("/api/v1/books/b1/drafts/d1:revise").contentType(MediaType.APPLICATION_JSON))
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.code").value("EB-40001"));
    verify(service, times(2))
        .revise(eq("u1"), eq("b1"), eq("d1"), isNull(), nullable(String.class), any());
  }

  @Test
  void reviseMissingBaseVersionMapsServiceNotFoundForNonMember() throws Exception {
    when(service.revise(eq("u1"), eq("b1"), eq("d1"), isNull(), any(), any()))
        .thenThrow(new BusinessException(ErrorCode.NOT_FOUND, "成稿不存在"));

    mockMvc
        .perform(
            post("/api/v1/books/b1/drafts/d1:revise")
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"title\":\"越权修改\"}"))
        .andExpect(status().isNotFound())
        .andExpect(jsonPath("$.code").value("EB-40401"));
  }

  @Test
  void reviseRejectsNonNumericBaseVersionAsInvalidRequest() throws Exception {
    mockMvc
        .perform(reviseRequest("\"abc\""))
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.code").value("EB-40000"));
    verifyNoInteractions(service);
  }

  @Test
  void reviseRequiresAuthenticatedUser() throws Exception {
    when(currentUser.resolve(any())).thenThrow(new BusinessException(ErrorCode.TOKEN_INVALID));

    mockMvc
        .perform(reviseRequest("1"))
        .andExpect(status().isUnauthorized())
        .andExpect(jsonPath("$.code").value("EB-40102"));
    verifyNoInteractions(service);
  }

  @Test
  void factsEndpointReturnsPendingAndCheckedCountWithEvidence() throws Exception {
    DraftWithParagraphs withFact = draftWithOneFact(FactResolution.PENDING, VerificationStatus.UNVERIFIED);
    when(service.get(eq("u1"), eq("d-fact"))).thenReturn(withFact);

    mockMvc
        .perform(get("/api/v1/drafts/d-fact/facts"))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.data.draftId").value("d-fact"))
        .andExpect(jsonPath("$.data.version").value(1))
        .andExpect(jsonPath("$.data.pendingFacts").value(1))
        .andExpect(jsonPath("$.data.checkedFacts").value(0))
        .andExpect(jsonPath("$.data.facts[0].id").value("f1"))
        .andExpect(jsonPath("$.data.facts[0].paragraphId").value("p1"))
        .andExpect(jsonPath("$.data.facts[0].orderNo").value(1))
        .andExpect(jsonPath("$.data.facts[0].type").value("NUMBER"))
        .andExpect(jsonPath("$.data.facts[0].value").value("两个"))
        .andExpect(jsonPath("$.data.facts[0].status").value("SUPPORTED"))
        .andExpect(jsonPath("$.data.facts[0].evidence").value("父亲买了两个肉包子。"))
        .andExpect(jsonPath("$.data.facts[0].resolution").value("PENDING"));
  }

  @Test
  void factsEndpointRequiresAuthenticatedUserAndHidesForeignDraft() throws Exception {
    when(currentUser.resolve(any())).thenThrow(new BusinessException(ErrorCode.TOKEN_INVALID));
    mockMvc
        .perform(get("/api/v1/drafts/d-fact/facts"))
        .andExpect(status().isUnauthorized())
        .andExpect(jsonPath("$.code").value("EB-40102"));
    doReturn(new User("u1", "demo@echobook.local", "演示用户", NOW))
        .when(currentUser)
        .resolve(any());
    when(service.get(eq("u1"), eq("d-foreign")))
        .thenThrow(new BusinessException(ErrorCode.NOT_FOUND, "成稿不存在"));
    mockMvc
        .perform(get("/api/v1/drafts/d-foreign/facts"))
        .andExpect(status().isNotFound())
        .andExpect(jsonPath("$.code").value("EB-40401"));
  }

  @Test
  void resolveFactEndpointPassesActionAndBaseVersionAndReturnsNewDraftView() throws Exception {
    DraftWithParagraphs resolved =
        draftWithOneFact(FactResolution.CONFIRMED, VerificationStatus.VERIFIED);
    when(service.resolveFact(eq("u1"), eq("d-fact"), eq("f1"), eq("confirm"), isNull(), eq(1)))
        .thenReturn(resolved);

    mockMvc
        .perform(
            post("/api/v1/drafts/d-fact:resolve-fact")
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"factId\":\"f1\",\"action\":\"confirm\",\"baseVersion\":1}"))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.data.id").value("d-fact"))
        .andExpect(jsonPath("$.data.pendingFacts").value(0))
        .andExpect(jsonPath("$.data.checkedFacts").value(1))
        .andExpect(jsonPath("$.data.paragraphs[0].verificationStatus").value("VERIFIED"))
        .andExpect(jsonPath("$.data.paragraphs[0].facts[0].resolution").value("CONFIRMED"));
    verify(service).resolveFact("u1", "d-fact", "f1", "confirm", null, 1);
  }

  @Test
  void resolveFactEndpointReturnsStaleVersionConflict() throws Exception {
    when(service.resolveFact(eq("u1"), eq("d-fact"), eq("f1"), eq("correct"), eq("新正文。"), eq(1)))
        .thenThrow(new BusinessException(ErrorCode.DRAFT_VERSION_CONFLICT, "成稿已有更新版本"));

    mockMvc
        .perform(
            post("/api/v1/drafts/d-fact:resolve-fact")
                .contentType(MediaType.APPLICATION_JSON)
                .content(
                    "{\"factId\":\"f1\",\"action\":\"correct\",\"correctedText\":\"新正文。\",\"baseVersion\":1}"))
        .andExpect(status().isConflict())
        .andExpect(jsonPath("$.code").value("EB-40902"));
  }

  private static DraftWithParagraphs draftWithOneFact(
      FactResolution resolution, VerificationStatus verificationStatus) {
    DraftFact fact =
        new DraftFact(
            "f1",
            "d-fact",
            "p1",
            1,
            FactType.NUMBER,
            "两个",
            FactStatus.SUPPORTED,
            "父亲买了两个肉包子。",
            resolution,
            resolution == FactResolution.CONFIRMED ? "u1" : null,
            resolution == FactResolution.CONFIRMED ? NOW : null);
    DraftParagraph paragraph =
        DraftParagraph.of(
            "p1",
            "d-fact",
            1,
            "父亲买了两个肉包子。",
            "父亲买了两个肉包子。",
            false,
            NOW,
            verificationStatus,
            List.of(fact));
    return new DraftWithParagraphs(
        new Draft(
            "d-fact", "b1", "s1", 1, "父亲带我去城南电影院", DraftStatus.DRAFT, "manual", NOW),
        List.of(paragraph));
  }

  private static org.springframework.test.web.servlet.RequestBuilder reviseRequest(
      String baseVersionJson) {
    return post("/api/v1/books/b1/drafts/d1:revise")
        .contentType(MediaType.APPLICATION_JSON)
        .content(
            "{\"baseVersion\":"
                + baseVersionJson
                + ",\"title\":\"新标题\",\"paragraphs\":["
                + "{\"text\":\"我改写的正文。\",\"sourceQuote\":\"跟着父亲去城南电影院\"}]}");
  }
}
