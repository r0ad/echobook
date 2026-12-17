package io.r0ad.echobook.application.conversation;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import io.r0ad.echobook.application.book.InMemoryBookRepository;
import io.r0ad.echobook.application.memory.InMemoryMemoryRepository;
import io.r0ad.echobook.application.story.InMemoryStoryRepository;
import io.r0ad.echobook.common.BusinessException;
import io.r0ad.echobook.common.ErrorCode;
import io.r0ad.echobook.domain.book.BookMember;
import io.r0ad.echobook.domain.book.MemberRole;
import io.r0ad.echobook.domain.conversation.Conversation;
import io.r0ad.echobook.domain.conversation.ConversationState;
import io.r0ad.echobook.domain.conversation.Message;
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

  @Test
  void importsOnlyUserWordsAsDraftStoriesInOriginalOrder() {
    Conversation conversation = service.create("u1", bookId, null);
    conversations.append(Message.user("m1", conversation.id(), "t1", "  我的父亲叫张伟，是个木匠。  ", NOW));
    conversations.append(Message.assistant("m2", conversation.id(), "t1", "他平时喜欢做什么？", NOW.plusMillis(1)));
    conversations.append(Message.user("m3", conversation.id(), "t2", "他常带我去河边钓鱼。", NOW.plusSeconds(1)));
    conversations.append(Message.system("m4", conversation.id(), "t2", "今天先到这，你讲的这些我都记下了。", NOW.plusSeconds(2)));

    List<Story> imported = service.importToBook("u1", conversation.id());

    assertThat(imported).hasSize(1);
    Story story = imported.get(0);
    assertThat(story.content()).isEqualTo("我的父亲叫张伟，是个木匠。\n\n他常带我去河边钓鱼。");
    assertThat(story.authorId()).isEqualTo("u1");
    assertThat(story.bookId()).isEqualTo(bookId);
    assertThat(story.status()).isEqualTo(StoryStatus.DRAFT);
    assertThat(story.wordCount()).isEqualTo(story.content().length());
    assertThat(stories.findByBookId(bookId)).extracting(Story::id).containsExactly(story.id());
  }

  @Test
  void rejectsImportWhenUserWordsAreShorterThanStoryMinimum() {
    Conversation conversation = service.create("u1", bookId, null);
    conversations.append(Message.user("m1", conversation.id(), "t1", "早饭吃了稀饭。", NOW));
    conversations.append(Message.assistant("m2", conversation.id(), "t1", "还有一些很小的细节和很长的问题吗？", NOW.plusMillis(1)));

    assertThatThrownBy(() -> service.importToBook("u1", conversation.id()))
        .isInstanceOf(BusinessException.class)
        .extracting(e -> ((BusinessException) e).errorCode())
        .isEqualTo(ErrorCode.STORY_TOO_SHORT);
    assertThat(stories.findByBookId(bookId)).isEmpty();
  }

  @Test
  void splitsMoreThanFiveThousandCharsAtMessageBoundaries() {
    Conversation conversation = service.create("u1", bookId, null);
    conversations.append(Message.user("m1", conversation.id(), "t1", "甲".repeat(2000), NOW));
    conversations.append(Message.user("m2", conversation.id(), "t2", "乙".repeat(2000), NOW.plusSeconds(1)));
    conversations.append(Message.user("m3", conversation.id(), "t3", "丙".repeat(2000), NOW.plusSeconds(2)));

    List<Story> imported = service.importToBook("u1", conversation.id());

    assertThat(imported).hasSize(2);
    assertThat(imported).allSatisfy(story -> {
      assertThat(story.wordCount()).isEqualTo(story.content().length());
      assertThat(story.content().length()).isBetween(Story.MIN_CHARS, Story.MAX_CHARS);
    });
    assertThat(imported.get(0).content()).isEqualTo("甲".repeat(2000) + "\n\n" + "乙".repeat(2000));
    assertThat(imported.get(1).content()).isEqualTo("丙".repeat(2000));
  }

  @Test
  void movesLastMessageToAvoidShortTailWhenSplitting() {
    Conversation conversation = service.create("u1", bookId, null);
    conversations.append(Message.user("m1", conversation.id(), "t1", "甲".repeat(2000), NOW));
    conversations.append(Message.user("m2", conversation.id(), "t2", "乙".repeat(1500), NOW.plusSeconds(1)));
    conversations.append(Message.user("m3", conversation.id(), "t3", "丙".repeat(1495), NOW.plusSeconds(2)));
    conversations.append(Message.user("m4", conversation.id(), "t4", "嗯", NOW.plusSeconds(3)));

    List<Story> imported = service.importToBook("u1", conversation.id());

    assertThat(imported).hasSize(2);
    assertThat(imported.get(0).content()).isEqualTo("甲".repeat(2000) + "\n\n" + "乙".repeat(1500));
    assertThat(imported.get(1).content()).isEqualTo("丙".repeat(1495) + "\n\n嗯");
  }

  @Test
  void repeatedImportIsIdempotentAndChangedWordsCreateANewSnapshot() {
    Conversation conversation = service.create("u1", bookId, null);
    String original = "我小时候和父亲住在河边，每天早上都能听见船笛声。";
    conversations.append(Message.user("m1", conversation.id(), "t1", original, NOW));

    List<Story> first = service.importToBook("u1", conversation.id());
    List<Story> second = service.importToBook("u1", conversation.id());

    assertThat(second).extracting(Story::id).containsExactlyElementsOf(first.stream().map(Story::id).toList());
    assertThat(stories.findByBookId(bookId)).hasSize(1);

    conversations.append(
        Message.user("m2", conversation.id(), "t2", "后来搬家时，我们把那只旧木箱也带走了。", NOW.plusSeconds(5)));
    List<Story> updated = service.importToBook("u1", conversation.id());

    assertThat(updated).hasSize(1);
    assertThat(updated.get(0).id()).isNotEqualTo(first.get(0).id());
    assertThat(updated.get(0).content()).contains("旧木箱").startsWith(original);
    assertThat(stories.findByBookId(bookId)).hasSize(2);
  }

  @Test
  void importRequiresWriterRoleAndHidesConversationFromNonMembers() {
    Conversation conversation = service.create("u1", bookId, null);
    conversations.append(Message.user("m1", conversation.id(), "t1", "我小时候和父亲住在河边，每天早上都能听见船笛声。", NOW));
    books.addMember(new BookMember(bookId, "u3", MemberRole.READER, NOW));

    assertThatThrownBy(() -> service.importToBook("u3", conversation.id()))
        .isInstanceOf(BusinessException.class)
        .extracting(e -> ((BusinessException) e).errorCode())
        .isEqualTo(ErrorCode.FORBIDDEN);
    assertThatThrownBy(() -> service.importToBook("u2", conversation.id()))
        .isInstanceOf(BusinessException.class)
        .extracting(e -> ((BusinessException) e).errorCode())
        .isEqualTo(ErrorCode.NOT_FOUND);
    assertThatThrownBy(() -> service.importToBook("u1", "missing"))
        .isInstanceOf(BusinessException.class)
        .extracting(e -> ((BusinessException) e).errorCode())
        .isEqualTo(ErrorCode.NOT_FOUND);
    assertThat(stories.findByBookId(bookId)).isEmpty();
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
    public List<io.r0ad.echobook.domain.conversation.Message> listUserMessages(String conversationId) {
      return messages.stream()
          .filter(m -> m.conversationId().equals(conversationId))
          .filter(m -> m.role() == MessageRole.USER)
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
