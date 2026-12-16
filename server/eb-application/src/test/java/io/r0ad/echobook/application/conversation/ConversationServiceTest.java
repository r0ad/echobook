package io.r0ad.echobook.application.conversation;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import io.r0ad.echobook.application.book.InMemoryBookRepository;
import io.r0ad.echobook.application.memory.InMemoryMemoryRepository;
import io.r0ad.echobook.application.story.InMemoryStoryRepository;
import io.r0ad.echobook.common.BusinessException;
import io.r0ad.echobook.common.ErrorCode;
import io.r0ad.echobook.domain.conversation.Conversation;
import io.r0ad.echobook.domain.conversation.ConversationState;
import io.r0ad.echobook.domain.conversation.MessageRole;
import io.r0ad.echobook.domain.conversation.ReplyGenerator;
import io.r0ad.echobook.domain.memory.Memory;
import io.r0ad.echobook.domain.memory.MemoryRepository;
import io.r0ad.echobook.domain.memory.MemoryStatus;
import io.r0ad.echobook.domain.memory.MemoryType;
import io.r0ad.echobook.domain.story.Story;
import io.r0ad.echobook.domain.story.StoryStatus;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class ConversationServiceTest {

  private static final Instant NOW = Instant.parse("2026-11-25T00:00:00Z");
  private static final Clock CLOCK = Clock.fixed(NOW, ZoneOffset.UTC);

  private InMemoryBookRepository books;
  private InMemoryStoryRepository stories;
  private InMemoryMemoryRepository memories;
  private InMemoryConversationRepository conversations;
  private ConversationService service;
  private String bookId;

  @BeforeEach
  void setUp() {
    books = new InMemoryBookRepository();
    stories = new InMemoryStoryRepository();
    memories = new InMemoryMemoryRepository();
    conversations = new InMemoryConversationRepository();
    service =
        new ConversationService(
            books,
            stories,
            memories,
            conversations,
            prompt -> new ReplyGenerator.Reply("那年你常去「" + quote(prompt) + "」吗？", false, "stub"),
            CLOCK,
            3);
    bookId = books.seed("我的一生", "u1").id();
  }

  private static String quote(ReplyGenerator.Prompt prompt) {
    return prompt.recentStories().isEmpty() ? "老地方" : "城南电影院";
  }

  @Test
  void createRequiresMember() {
    Conversation conversation = service.create("u1", bookId, null);
    assertThat(conversation.bookId()).isEqualTo(bookId);
    assertThat(conversation.state()).isEqualTo(ConversationState.IDLE);

    assertThatThrownBy(() -> service.create("u2", bookId, null))
        .isInstanceOf(BusinessException.class)
        .extracting(e -> ((BusinessException) e).errorCode())
        .isEqualTo(ErrorCode.NOT_FOUND);
  }

  @Test
  void postMessageStoresUserAndAssistantUnderSameTurn() {
    Conversation conversation = service.create("u1", bookId, null);
    seedStory("小时候最难忘的是去城南电影院看露天电影，散场时天上都是星星。");

    ConversationTurn turn = service.postMessage("u1", conversation.id(), "  后来呢？  ");

    assertThat(turn.userMessage().content()).isEqualTo("后来呢？");
    assertThat(turn.userMessage().role()).isEqualTo(MessageRole.USER);
    assertThat(turn.reply().role()).isEqualTo(MessageRole.ASSISTANT);
    assertThat(turn.userMessage().turnId()).isEqualTo(turn.reply().turnId());
    assertThat(conversations.listMessages(conversation.id(), 10)).hasSize(2);
    assertThat(turn.conversation().state()).isEqualTo(ConversationState.IDLE);
  }

  @Test
  void fourthMessageClosesConversationWithoutExtraAssistant() {
    Conversation conversation = service.create("u1", bookId, null);
    seedStory("小时候最难忘的是去城南电影院看露天电影，散场时天上都是星星。");

    service.postMessage("u1", conversation.id(), "第一段");
    service.postMessage("u1", conversation.id(), "第二段");
    service.postMessage("u1", conversation.id(), "第三段");
    ConversationTurn fourth = service.postMessage("u1", conversation.id(), "第四段");

    assertThat(fourth.reply().role()).isEqualTo(MessageRole.SYSTEM);
    assertThat(fourth.reply().content()).contains("今天先到这");
    assertThat(fourth.conversation().state()).isEqualTo(ConversationState.FINISHED);
    assertThat(conversations.countAssistantMessages(conversation.id())).isEqualTo(3);
  }

  @Test
  void blankMessageRejected() {
    Conversation conversation = service.create("u1", bookId, null);

    assertThatThrownBy(() -> service.postMessage("u1", conversation.id(), "   "))
        .isInstanceOf(BusinessException.class)
        .extracting(e -> ((BusinessException) e).errorCode())
        .isEqualTo(ErrorCode.VALIDATION_FAILED);
  }

  @Test
  void generatorFailureFallsBackAndStillPersists() {
    Conversation conversation = service.create("u1", bookId, null);
    ReplyGenerator broken =
        prompt -> {
          throw new IllegalStateException("boom");
        };
    ConversationService fallbackService =
        new ConversationService(
            books, stories, memories, conversations, broken, CLOCK, 3);

    ConversationTurn turn = fallbackService.postMessage("u1", conversation.id(), "那年我十岁");

    assertThat(turn.reply().content()).startsWith("[降级]");
    assertThat(conversations.listMessages(conversation.id(), 10)).hasSize(2);
  }

  @Test
  void pauseKeepsLastTurnAndAllowsContinue() {
    Conversation conversation = service.create("u1", bookId, null);
    seedStory("小时候最难忘的是去城南电影院看露天电影，散场时天上都是星星。");
    ConversationTurn first = service.postMessage("u1", conversation.id(), "那年的夏天");

    Conversation paused = service.pause("u1", conversation.id());
    assertThat(paused.state()).isEqualTo(ConversationState.PAUSED);
    assertThat(paused.lastTurnId()).isEqualTo(first.userMessage().turnId());

    ConversationTurn resumed = service.postMessage("u1", conversation.id(), "后来呢");
    assertThat(resumed.conversation().state()).isIn(ConversationState.IDLE, ConversationState.PAUSED);
  }

  @Test
  void closingSessionStoresSummaryMadeOnlyFromUserWords() {
    Conversation conversation = service.create("u1", bookId, null);
    seedStory("小时候最难忘的是去城南电影院看露天电影，散场时天上都是星星。");
    service.postMessage("u1", conversation.id(), "第一段");
    service.postMessage("u1", conversation.id(), "第二段");
    service.postMessage("u1", conversation.id(), "第三段");
    ConversationTurn fourth = service.postMessage("u1", conversation.id(), "第四段");

    assertThat(fourth.conversation().summary())
        .isNotNull()
        .contains("第一段")
        .contains("第四段")
        .doesNotContain("今天先到这");
  }

  @Test
  void newSessionCarriesPreviousSummaryIntoPrompt() {
    Conversation first = service.create("u1", bookId, null);
    service.postMessage("u1", first.id(), "那年我十岁，住在城南");
    Conversation paused = service.pause("u1", first.id());
    assertThat(paused.summary()).contains("那年我十岁");

    java.util.concurrent.atomic.AtomicReference<ReplyGenerator.Prompt> captured =
        new java.util.concurrent.atomic.AtomicReference<>();
    ConversationService recording =
        new ConversationService(
            books,
            stories,
            memories,
            conversations,
            prompt -> {
              captured.set(prompt);
              return new ReplyGenerator.Reply("后来呢？", false, "stub");
            },
            CLOCK,
            3);
    Conversation second = recording.create("u1", bookId, null);

    recording.postMessage("u1", second.id(), "后来搬去了城北");

    assertThat(captured.get().priorSummary()).contains("那年我十岁");
  }

  @Test
  void openingMessageIsCreatedOnceAndReused() {
    Conversation conversation = service.create("u1", bookId, null);

    var first = service.openingMessage("u1", conversation.id());
    var second = service.openingMessage("u1", conversation.id());

    assertThat(first.role()).isEqualTo(MessageRole.ASSISTANT);
    assertThat(first.content()).isNotBlank();
    assertThat(second.id()).isEqualTo(first.id());
    assertThat(conversations.countAssistantMessages(conversation.id())).isEqualTo(1);
  }

  @Test
  void postMessagePassesOnlyConfirmedMemoriesToPrompt() {
    Conversation conversation = service.create("u1", bookId, null);
    memories.save(confirmedMemory("m-confirmed", bookId, "s-ctx", "城南电影院"));
    memories.save(candidateMemory("m-pending", bookId, "s-pending", "pending 电影院"));
    memories.save(
        confirmedMemory("m-dismissed", bookId, "s-dismissed", "dismissed 电影院")
            .withStatus(MemoryStatus.DISMISSED, NOW.plusSeconds(1)));
    memories.save(confirmedMemory("m-other-book", "other-book", "s-other", "other 电影院"));
    List<ReplyGenerator.Prompt> prompts = new ArrayList<>();
    ConversationService capturing =
        new ConversationService(
            books,
            stories,
            memories,
            conversations,
            prompt -> {
              prompts.add(prompt);
              return new ReplyGenerator.Reply("还记得城南电影院吗？", false, "stub");
            },
            CLOCK,
            3);

    capturing.postMessage("u1", conversation.id(), "后来我又去了城南电影院");

    assertThat(prompts).hasSize(1);
    assertThat(prompts.get(0).memoryContext())
        .containsExactly("[地点] 城南电影院 — 出处：讲述 s-ctx「去城南电影院看电影」");
  }

  @Test
  void memoryReadFailureDegradesToEmptyContextWithoutBlockingReply() {
    Conversation conversation = service.create("u1", bookId, null);
    MemoryRepository failing =
        new MemoryRepository() {
          @Override
          public Memory save(Memory memory) {
            throw new UnsupportedOperationException();
          }

          @Override
          public Optional<Memory> findById(String id) {
            throw new UnsupportedOperationException();
          }

          @Override
          public Optional<Memory> findBySource(
              String storyId, MemoryType type, String normalizedValue) {
            throw new UnsupportedOperationException();
          }

          @Override
          public List<Memory> listByBook(
              String bookId, java.util.Collection<MemoryStatus> statuses) {
            throw new IllegalStateException("database offline");
          }

          @Override
          public List<Memory> listByStory(String storyId) {
            throw new UnsupportedOperationException();
          }
        };
    List<ReplyGenerator.Prompt> prompts = new ArrayList<>();
    ConversationService degraded =
        new ConversationService(
            books,
            stories,
            failing,
            conversations,
            prompt -> {
              prompts.add(prompt);
              return new ReplyGenerator.Reply("后来呢？", false, "stub");
            },
            CLOCK,
            3);

    ConversationTurn turn = degraded.postMessage("u1", conversation.id(), "那年夏天");

    assertThat(prompts).hasSize(1);
    assertThat(prompts.get(0).memoryContext()).isEmpty();
    assertThat(turn.reply().content()).isEqualTo("后来呢？");
    assertThat(conversations.listMessages(conversation.id(), 10)).hasSize(2);
  }

  private Memory confirmedMemory(
      String id, String bookId, String storyId, String value) {
    return candidateMemory(id, bookId, storyId, value)
        .withStatus(MemoryStatus.CONFIRMED, NOW);
  }

  private Memory candidateMemory(
      String id, String bookId, String storyId, String value) {
    return Memory.candidate(
        id, bookId, storyId, MemoryType.PLACE, value, "去城南电影院看电影", NOW);
  }

  private void seedStory(String content) {
    stories.save(
        new Story(
            java.util.UUID.randomUUID().toString(),
            bookId,
            "u1",
            content,
            StoryStatus.DONE,
            content.length(),
            NOW,
            NOW));
  }

  static final class InMemoryConversationRepository
      implements io.r0ad.echobook.domain.conversation.ConversationRepository {

    private final List<Conversation> conversations = new ArrayList<>();
    private final List<io.r0ad.echobook.domain.conversation.Message> messages = new ArrayList<>();

    @Override
    public void save(Conversation conversation) {
      conversations.removeIf(c -> c.id().equals(conversation.id()));
      conversations.add(conversation);
    }

    @Override
    public java.util.Optional<Conversation> findById(String id) {
      return conversations.stream().filter(c -> c.id().equals(id)).findFirst();
    }

    @Override
    public void append(io.r0ad.echobook.domain.conversation.Message message) {
      messages.add(message);
    }

    @Override
    public List<io.r0ad.echobook.domain.conversation.Message> listMessages(String conversationId, int limit) {
      return messages.stream()
          .filter(m -> m.conversationId().equals(conversationId))
          .limit(limit)
          .toList();
    }

    @Override
    public int countAssistantMessages(String conversationId) {
      return (int)
          messages.stream()
              .filter(m -> m.conversationId().equals(conversationId))
              .filter(m -> m.role() == MessageRole.ASSISTANT)
              .count();
    }

    @Override
    public java.util.Optional<io.r0ad.echobook.domain.conversation.Message> findLastAssistantMessage(
        String conversationId) {
      return messages.stream()
          .filter(m -> m.conversationId().equals(conversationId))
          .filter(m -> m.role() == MessageRole.ASSISTANT)
          .reduce((a, b) -> b);
    }

    @Override
    public java.util.Optional<Conversation> findLatestSummary(
        String bookId, String excludeConversationId) {
      return conversations.stream()
          .filter(c -> c.bookId().equals(bookId))
          .filter(c -> !c.id().equals(excludeConversationId))
          .filter(c -> c.summary() != null && !c.summary().isBlank())
          .max(java.util.Comparator.comparing(Conversation::updatedAt));
    }
  }
}
