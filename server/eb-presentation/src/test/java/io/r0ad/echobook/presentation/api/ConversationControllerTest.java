package io.r0ad.echobook.presentation.api;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.BDDMockito.given;
import static org.mockito.BDDMockito.willThrow;
import static org.mockito.Mockito.mock;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.asyncDispatch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.request;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import io.r0ad.echobook.application.conversation.ConversationDetail;
import io.r0ad.echobook.application.conversation.ConversationService;
import io.r0ad.echobook.application.conversation.ConversationTurn;
import io.r0ad.echobook.common.BusinessException;
import io.r0ad.echobook.common.ErrorCode;
import io.r0ad.echobook.domain.conversation.Conversation;
import io.r0ad.echobook.domain.conversation.ConversationState;
import io.r0ad.echobook.domain.conversation.Message;
import io.r0ad.echobook.domain.story.Story;
import io.r0ad.echobook.domain.story.StoryStatus;
import io.r0ad.echobook.domain.user.User;
import io.r0ad.echobook.presentation.web.CurrentUserResolver;
import io.r0ad.echobook.presentation.web.GlobalExceptionHandler;
import java.time.Instant;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.validation.beanvalidation.LocalValidatorFactoryBean;

class ConversationControllerTest {

  private static final User USER =
      new User("u1", "demo@echobook.local", "演示用户", Instant.parse("2026-11-25T00:00:00Z"));
  private static final Instant NOW = Instant.parse("2026-11-25T01:00:00Z");
  private static final Conversation CONVERSATION = Conversation.create("c1", "b1", null, NOW);

  private ConversationService conversations;
  private CurrentUserResolver currentUser;
  private MockMvc mockMvc;

  @BeforeEach
  void setUp() {
    conversations = mock(ConversationService.class);
    currentUser = mock(CurrentUserResolver.class);
    given(currentUser.resolve(any())).willReturn(USER);

    LocalValidatorFactoryBean validator = new LocalValidatorFactoryBean();
    validator.afterPropertiesSet();

    mockMvc =
        MockMvcBuilders.standaloneSetup(new ConversationController(conversations, currentUser))
            .setControllerAdvice(new GlobalExceptionHandler())
            .setValidator(validator)
            .build();
  }

  @Test
  void createReturns201AndConversation() throws Exception {
    given(conversations.create("u1", "b1", null)).willReturn(CONVERSATION);

    mockMvc
        .perform(
            post("/api/v1/books/b1/conversations")
                .contentType(MediaType.APPLICATION_JSON)
                .content("{}"))
        .andExpect(status().isCreated())
        .andExpect(jsonPath("$.code").value("0"))
        .andExpect(jsonPath("$.data.id").value("c1"))
        .andExpect(jsonPath("$.data.state").value("idle"));
  }

  @Test
  void getReturnsConversationAndMessages() throws Exception {
    Message assistant =
        Message.assistant("m1", "c1", "t1", "那年你常去城南电影院吗？", NOW);
    given(conversations.detail("u1", "c1"))
        .willReturn(new ConversationDetail(CONVERSATION, List.of(assistant)));

    mockMvc
        .perform(
            get("/api/v1/conversations/c1"))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.data.conversation.id").value("c1"))
        .andExpect(jsonPath("$.data.messages[0].role").value("assistant"));
  }

  @Test
  void postMessageReturnsTurn() throws Exception {
    Message user = Message.user("m1", "c1", "t1", "那年夏天", NOW);
    Message reply = Message.assistant("m2", "c1", "t1", "后来呢？", NOW);
    given(conversations.postMessage("u1", "c1", "那年夏天"))
        .willReturn(new ConversationTurn(CONVERSATION, user, reply));

    mockMvc
        .perform(
            post("/api/v1/conversations/c1/messages")
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"content\":\"那年夏天\"}"))
        .andExpect(status().isCreated())
        .andExpect(jsonPath("$.data.userMessage.content").value("那年夏天"))
        .andExpect(jsonPath("$.data.reply.content").value("后来呢？"));
  }

  @Test
  void blankMessageReturns400() throws Exception {
    mockMvc
        .perform(
            post("/api/v1/conversations/c1/messages")
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"content\":\"  \"}"))
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.code").value("EB-40001"));
  }

  @Test
  void pauseReturnsPausedState() throws Exception {
    given(conversations.pause("u1", "c1"))
        .willReturn(CONVERSATION.withState(ConversationState.PAUSED, NOW));

    mockMvc
        .perform(
            post("/api/v1/conversations/c1:pause"))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.data.state").value("paused"));
  }

  @Test
  void importToBookReturnsDraftStories() throws Exception {
    String original = "我小时候和父亲住在河边，每天早上都能听见船笛声。";
    Story story =
        new Story(
            "s1",
            "b1",
            "u1",
            original,
            StoryStatus.DRAFT,
            original.length(),
            NOW,
            NOW);
    given(conversations.importToBook("u1", "c1")).willReturn(List.of(story));

    mockMvc
        .perform(post("/api/v1/conversations/c1:import-to-book"))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.code").value("0"))
        .andExpect(jsonPath("$.data[0].id").value("s1"))
        .andExpect(jsonPath("$.data[0].status").value("draft"))
        .andExpect(jsonPath("$.data[0].wordCount").value(original.length()));
  }

  @Test
  void importToBookMapsShortContentReadonlyAndMissingToErrorCodes() throws Exception {
    willThrow(new BusinessException(ErrorCode.STORY_TOO_SHORT, "讲述内容太短"))
        .given(conversations)
        .importToBook("u1", "c1");
    mockMvc
        .perform(post("/api/v1/conversations/c1:import-to-book"))
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.code").value("EB-40002"));

    willThrow(new BusinessException(ErrorCode.FORBIDDEN, "读者不能修改本书内容"))
        .given(conversations)
        .importToBook("u1", "c1");
    mockMvc
        .perform(post("/api/v1/conversations/c1:import-to-book"))
        .andExpect(status().isForbidden())
        .andExpect(jsonPath("$.code").value("EB-40301"));

    willThrow(new BusinessException(ErrorCode.NOT_FOUND, "会话不存在"))
        .given(conversations)
        .importToBook("u1", "c1");
    mockMvc
        .perform(post("/api/v1/conversations/c1:import-to-book"))
        .andExpect(status().isNotFound())
        .andExpect(jsonPath("$.code").value("EB-40401"));
  }

  @Test
  void streamReplaysAssistantWithExpectedEventSequence() throws Exception {
    Message assistant =
        Message.assistant("m1", "c1", "t1", "那年你常去城南电影院吗？后来呢？", NOW);
    given(conversations.detail("u1", "c1"))
        .willReturn(new ConversationDetail(CONVERSATION, List.of(assistant)));

    MvcResult result =
        mockMvc
            .perform(
                get("/api/v1/conversations/c1/stream")
                    .accept(MediaType.TEXT_EVENT_STREAM))
            .andExpect(request().asyncStarted())
            .andReturn();

    mockMvc
        .perform(asyncDispatch(result))
        .andExpect(status().isOk())
        .andExpect(
            content().contentTypeCompatibleWith(MediaType.TEXT_EVENT_STREAM))
        .andExpect(
            content().string(org.hamcrest.Matchers.containsString("event:conversation.state")))
        .andExpect(content().string(org.hamcrest.Matchers.containsString("event:message.delta")))
        .andExpect(content().string(org.hamcrest.Matchers.containsString("event:message.done")));
  }

  @Test
  void streamCreatesOpeningWhenNoAssistantExists() throws Exception {
    Message opening =
        Message.assistant("m0", "c1", "t0", "先从最早的一段讲起吧，你小时候住在哪里？", NOW);
    given(conversations.detail("u1", "c1"))
        .willReturn(new ConversationDetail(CONVERSATION, List.of()));
    given(conversations.openingMessage("u1", "c1")).willReturn(opening);

    MvcResult result =
        mockMvc
            .perform(
                get("/api/v1/conversations/c1/stream")
                    .accept(MediaType.TEXT_EVENT_STREAM))
            .andExpect(request().asyncStarted())
            .andReturn();

    mockMvc
        .perform(asyncDispatch(result))
        .andExpect(status().isOk())
        .andExpect(content().string(org.hamcrest.Matchers.containsString("event:message.done")));
  }

  @Test
  void streamReplaysSystemClosingInsteadOfPreviousAssistant() throws Exception {
    Message previous =
        Message.assistant("m1", "c1", "t1", "那时的早饭，除了稀饭糊糊，还吃过别的吗？", NOW);
    Message closing =
        Message.system("closing", "c1", "t2", "今天先到这，你讲的这些我都记下了。下次想接着讲，随时点开。", NOW.plusSeconds(1));
    given(conversations.detail("u1", "c1"))
        .willReturn(new ConversationDetail(CONVERSATION, List.of(previous, closing)));

    MvcResult result =
        mockMvc
            .perform(
                get("/api/v1/conversations/c1/stream")
                    .accept(MediaType.TEXT_EVENT_STREAM))
            .andExpect(request().asyncStarted())
            .andReturn();

    mockMvc
        .perform(asyncDispatch(result))
        .andExpect(status().isOk())
        .andExpect(content().string(org.hamcrest.Matchers.containsString("\"messageId\":\"closing\"")))
        .andExpect(content().string(org.hamcrest.Matchers.containsString("\"role\":\"system\"")));
  }
}
