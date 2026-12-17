package io.r0ad.echobook.application.conversation;

import io.r0ad.echobook.common.BusinessException;
import io.r0ad.echobook.common.ErrorCode;
import io.r0ad.echobook.domain.book.Book;
import io.r0ad.echobook.domain.book.BookRepository;
import io.r0ad.echobook.domain.conversation.Conversation;
import io.r0ad.echobook.domain.conversation.ConversationRepository;
import io.r0ad.echobook.domain.conversation.ConversationState;
import io.r0ad.echobook.domain.conversation.Message;
import io.r0ad.echobook.domain.conversation.ReplyGenerator;
import io.r0ad.echobook.domain.memory.MemoryRepository;
import io.r0ad.echobook.domain.story.Story;
import io.r0ad.echobook.domain.story.StoryRepository;
import io.r0ad.echobook.domain.story.StoryStatus;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Clock;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HexFormat;
import java.util.List;
import java.util.UUID;

/** 会话的应用服务：成员校验、只追加消息、追问上限、降级与暂停。 */
public class ConversationService {

  private static final int RECENT_STORY_LIMIT = 3;
  private static final int STORY_EXCERPT_LIMIT = 300;
  private static final int MESSAGE_PAGE_LIMIT = 100;
  private static final int SUMMARY_MAX_CHARS = 300;
  private static final String CLOSING =
      "今天先到这，你讲的这些我都记下了。下次想接着讲，随时点开。";
  private static final String FALLBACK_PREFIX = "[降级] ";

  private final BookRepository books;
  private final StoryRepository stories;
  private final BookContextAssembler context;
  private final ConversationRepository conversations;
  private final ReplyGenerator generator;
  private final Clock clock;
  private final int maxReplies;

  public ConversationService(
      BookRepository books,
      StoryRepository stories,
      MemoryRepository memories,
      ConversationRepository conversations,
      ReplyGenerator generator,
      Clock clock,
      int maxReplies) {
    this.books = books;
    this.stories = stories;
    this.context = new BookContextAssembler(memories);
    this.conversations = conversations;
    this.generator = generator;
    this.clock = clock;
    this.maxReplies = Math.max(1, maxReplies);
  }

  public Conversation create(String userId, String bookId, String storytellerId) {
    if (!books.isMember(bookId, userId)) {
      throw new BusinessException(ErrorCode.NOT_FOUND, "书不存在");
    }
    io.r0ad.echobook.application.book.BookAccess.requireWriter(books, bookId, userId);
    Instant now = clock.instant();
    Conversation conversation =
        Conversation.create(UUID.randomUUID().toString(), bookId, storytellerId, now);
    conversations.save(conversation);
    return conversation;
  }

  public ConversationDetail detail(String userId, String conversationId) {
    Conversation conversation = requireConversation(userId, conversationId);
    return new ConversationDetail(
        conversation, conversations.listMessages(conversation.id(), MESSAGE_PAGE_LIMIT));
  }

  public Message lastAssistant(String userId, String conversationId) {
    requireConversation(userId, conversationId);
    return conversations.findLastAssistantMessage(conversationId).orElse(null);
  }

  /** 流式端点在没有 assistant 消息时先补一条开场追问；已有则原样返回。 */
  public Message openingMessage(String userId, String conversationId) {
    Conversation conversation = requireConversation(userId, conversationId);
    Message existing = conversations.findLastAssistantMessage(conversationId).orElse(null);
    if (existing != null) {
      return existing;
    }
    Instant now = clock.instant();
    String turnId = UUID.randomUUID().toString();
    String text = generateReply(conversation, "", 0, now);
    Message opening =
        Message.assistant(UUID.randomUUID().toString(), conversationId, turnId, text, now.plusMillis(1));
    conversations.append(opening);
    conversations.save(conversation.withLastTurn(turnId, now));
    return opening;
  }

  public ConversationTurn postMessage(String userId, String conversationId, String content) {
    Conversation conversation = requireConversation(userId, conversationId);
    io.r0ad.echobook.application.book.BookAccess.requireWriter(books, conversation.bookId(), userId);
    String text = content == null ? "" : content.strip();
    if (text.isEmpty() || text.length() > Message.MAX_CONTENT_LENGTH) {
      throw new BusinessException(
          ErrorCode.VALIDATION_FAILED, "消息不能为空，且最多 " + Message.MAX_CONTENT_LENGTH + " 个字符");
    }

    Instant now = clock.instant();
    String turnId = UUID.randomUUID().toString();
    Message userMessage =
        Message.user(UUID.randomUUID().toString(), conversationId, turnId, text, now);
    conversations.append(userMessage);

    int answered = conversations.countAssistantMessages(conversationId);
    if (answered >= maxReplies) {
      Message closing =
          Message.system(UUID.randomUUID().toString(), conversationId, turnId, CLOSING, now.plusMillis(1));
      conversations.append(closing);
      Conversation finished =
          conversation.withLastTurn(turnId, now).withState(ConversationState.FINISHED, now);
      String summary = summaryOf(conversations.listMessages(conversationId, MESSAGE_PAGE_LIMIT));
      if (summary != null) {
        finished = finished.withSummary(summary, now);
      }
      conversations.save(finished);
      return new ConversationTurn(finished, userMessage, closing);
    }

    String replyText = generateReply(conversation, text, answered, now);
    Message reply =
        Message.assistant(UUID.randomUUID().toString(), conversationId, turnId, replyText, now.plusMillis(1));
    conversations.append(reply);

    Conversation updated = conversation.withLastTurn(turnId, now).withState(ConversationState.IDLE, now);
    conversations.save(updated);
    return new ConversationTurn(updated, userMessage, reply);
  }

  public Conversation pause(String userId, String conversationId) {
    Conversation conversation = requireConversation(userId, conversationId);
    io.r0ad.echobook.application.book.BookAccess.requireWriter(books, conversation.bookId(), userId);
    Instant now = clock.instant();
    Conversation paused = conversation.withState(ConversationState.PAUSED, now);
    String summary = summaryOf(conversations.listMessages(conversationId, MESSAGE_PAGE_LIMIT));
    if (summary != null) {
      paused = paused.withSummary(summary, now);
    }
    conversations.save(paused);
    return paused;
  }

  /**
   * 用户确认后把会话中的用户原话保存为草稿讲述。只接收用户消息，不把助手提问、系统收尾带入成稿。
   * 同一用户对相同分块内容重复导入由讲述幂等键去重；新增原话会形成新快照。
   */
  public List<Story> importToBook(String userId, String conversationId) {
    Conversation conversation = requireConversation(userId, conversationId);
    io.r0ad.echobook.application.book.BookAccess.requireWriter(
        books, conversation.bookId(), userId);
    List<String> chunks = importChunks(conversations.listUserMessages(conversationId));
    Instant now = clock.instant();
    List<Story> imported = new ArrayList<>();
    for (String content : chunks) {
      String key = importKey(conversationId, content);
      Story story =
          stories
              .findByIdempotencyKey(conversation.bookId(), userId, key)
              .orElseGet(
                  () -> {
                    Story created =
                        new Story(
                            UUID.randomUUID().toString(),
                            conversation.bookId(),
                            userId,
                            content,
                            StoryStatus.DRAFT,
                            content.length(),
                            now,
                            now);
                    stories.save(created, key);
                    return created;
                  });
      imported.add(story);
    }
    return imported;
  }

  private static List<String> importChunks(List<Message> messages) {
    List<String> words =
        messages.stream()
            .filter(message -> message.role() == io.r0ad.echobook.domain.conversation.MessageRole.USER)
            .map(Message::content)
            .filter(content -> content != null)
            .map(String::strip)
            .filter(content -> !content.isEmpty())
            .toList();
    String spoken = String.join("\n\n", words);
    if (spoken.length() < Story.MIN_CHARS) {
      throw new BusinessException(
          ErrorCode.STORY_TOO_SHORT, "原话还不足 20 字，再讲几句就能收进书中");
    }

    List<List<String>> groups = new ArrayList<>();
    List<String> current = new ArrayList<>();
    int currentLength = 0;
    for (String word : words) {
      int extra = current.isEmpty() ? word.length() : 2 + word.length();
      if (!current.isEmpty() && currentLength + extra > Story.MAX_CHARS) {
        groups.add(current);
        current = new ArrayList<>();
        currentLength = 0;
        extra = word.length();
      }
      current.add(word);
      currentLength += extra;
    }
    if (!current.isEmpty()) {
      groups.add(current);
    }

    // 尾段不足 20 字时，从上一段按消息边界往前挪，保证每条讲述都能通过领域长度校验。
    if (groups.size() > 1) {
      List<String> last = groups.get(groups.size() - 1);
      List<String> previous = groups.get(groups.size() - 2);
      while (joinedLength(last) < Story.MIN_CHARS && previous.size() > 1) {
        last.add(0, previous.remove(previous.size() - 1));
      }
    }
    return groups.stream().map(group -> String.join("\n\n", group)).toList();
  }

  private static int joinedLength(List<String> words) {
    return String.join("\n\n", words).length();
  }

  private static String importKey(String conversationId, String content) {
    try {
      byte[] digest =
          MessageDigest.getInstance("SHA-256").digest(content.getBytes(StandardCharsets.UTF_8));
      String fingerprint = HexFormat.of().formatHex(digest).substring(0, 32);
      return "conversation-import:" + conversationId + ":" + fingerprint;
    } catch (NoSuchAlgorithmException e) {
      throw new IllegalStateException("SHA-256 is unavailable", e);
    }
  }

  private Conversation requireConversation(String userId, String conversationId) {
    Conversation conversation =
        conversations
            .findById(conversationId)
            .orElseThrow(() -> new BusinessException(ErrorCode.NOT_FOUND, "会话不存在"));
    if (!books.isMember(conversation.bookId(), userId)) {
      throw new BusinessException(ErrorCode.NOT_FOUND, "会话不存在");
    }
    return conversation;
  }

  private String generateReply(Conversation conversation, String text, int answered, Instant now) {
    List<Story> recent =
        stories.findByBookId(conversation.bookId()).stream()
            .sorted(Comparator.comparing(Story::createdAt).reversed())
            .limit(RECENT_STORY_LIMIT)
            .toList();
    List<String> excerpts =
        recent.stream().map(story -> excerpt(story.content())).toList();
    String bookTitle =
        books.findById(conversation.bookId()).map(Book::title).orElse("这本书");
    ReplyGenerator.Prompt prompt =
        new ReplyGenerator.Prompt(
            bookTitle,
            excerpts,
            text,
            answered + 1,
            memoryContext(conversation, text),
            priorSummary(conversation));
    try {
      ReplyGenerator.Reply reply = generator.generate(prompt);
      if (reply == null || reply.text() == null || reply.text().isBlank()) {
        return fallback(recent);
      }
      String value = reply.text().strip();
      return value.length() > Message.MAX_CONTENT_LENGTH
          ? value.substring(0, Message.MAX_CONTENT_LENGTH)
          : value;
    } catch (RuntimeException e) {
      return fallback(recent);
    }
  }

  private List<String> memoryContext(Conversation conversation, String text) {
    try {
      return context.assemble(conversation.bookId(), text).stream()
          .map(BookContextAssembler::format)
          .toList();
    } catch (RuntimeException e) {
      return List.of();
    }
  }

  private String fallback(List<Story> recent) {
    String quote = recent.isEmpty() ? "这一段" : quoteFrom(recent.get(0).content());
    return FALLBACK_PREFIX + "我先记下你说的这段。可以再讲讲「" + quote + "」当时的样子吗？";
  }

  private String priorSummary(Conversation conversation) {
    if (conversation.summary() != null) {
      return conversation.summary();
    }
    return conversations
        .findLatestSummary(conversation.bookId(), conversation.id())
        .map(Conversation::summary)
        .orElse("");
  }

  /** 只拼接用户自己的原话，不生成新事实；超长时截断并留下省略号。 */
  static String summaryOf(List<Message> messages) {
    String joined =
        messages.stream()
            .filter(message -> message.role() == io.r0ad.echobook.domain.conversation.MessageRole.USER)
            .map(Message::content)
            .map(String::strip)
            .filter(content -> !content.isEmpty())
            .reduce((a, b) -> a + "；" + b)
            .orElse("");
    if (joined.isEmpty()) {
      return null;
    }
    return joined.length() > SUMMARY_MAX_CHARS
        ? joined.substring(0, SUMMARY_MAX_CHARS) + "…"
        : joined;
  }

  private static String excerpt(String content) {
    if (content == null) {
      return "";
    }
    String stripped = content.strip();
    return stripped.length() > STORY_EXCERPT_LIMIT
        ? stripped.substring(0, STORY_EXCERPT_LIMIT)
        : stripped;
  }

  private static String quoteFrom(String content) {
    String stripped = content == null ? "" : content.strip();
    if (stripped.isEmpty()) {
      return "这一段";
    }
    int start = Math.max(0, stripped.length() - 8);
    String tail = stripped.substring(start);
    while (!tail.isEmpty() && "，。！？、；：“”‘’…".indexOf(tail.charAt(tail.length() - 1)) >= 0) {
      tail = tail.substring(0, tail.length() - 1);
    }
    return tail.length() >= 2 ? tail : "这一段";
  }
}
