package io.r0ad.echobook.infrastructure.config;

import io.r0ad.echobook.application.asset.AssetService;
import io.r0ad.echobook.application.auth.AuthService;
import io.r0ad.echobook.application.auth.AccountDeletionService;
import io.r0ad.echobook.application.audit.AuditService;
import io.r0ad.echobook.application.book.BookService;
import io.r0ad.echobook.application.conversation.ConversationService;
import io.r0ad.echobook.application.draft.DraftService;
import io.r0ad.echobook.application.draft.FinalSelectionService;
import io.r0ad.echobook.application.draft.StubDraftGenerator;
import io.r0ad.echobook.application.guest.GuestCaptureService;
import io.r0ad.echobook.application.memory.MemoryService;
import io.r0ad.echobook.application.memory.RuleBasedMemoryExtractor;
import io.r0ad.echobook.application.outline.KeywordOutlineThemeClassifier;
import io.r0ad.echobook.application.outline.OutlineService;
import io.r0ad.echobook.application.render.PreviewRenderer;
import io.r0ad.echobook.application.render.PreviewService;
import io.r0ad.echobook.application.story.StoryService;
import io.r0ad.echobook.application.share.ShareLinkService;
import io.r0ad.echobook.domain.share.ShareLinkRepository;
import io.r0ad.echobook.domain.asset.AssetRepository;
import io.r0ad.echobook.domain.asset.AssetStorage;
import io.r0ad.echobook.domain.auth.PasswordHasher;
import io.r0ad.echobook.domain.auth.TokenService;
import io.r0ad.echobook.domain.book.BookRepository;
import io.r0ad.echobook.domain.audit.AuditLogRepository;
import io.r0ad.echobook.domain.conversation.ConversationRepository;
import io.r0ad.echobook.domain.conversation.ReplyGenerator;
import io.r0ad.echobook.domain.draft.DraftGenerator;
import io.r0ad.echobook.domain.draft.DraftRepository;
import io.r0ad.echobook.domain.draft.StoryConfirmationRepository;
import io.r0ad.echobook.domain.guest.GuestCaptureInviteRepository;
import io.r0ad.echobook.domain.memory.MemoryExtractor;
import io.r0ad.echobook.domain.memory.MemoryRepository;
import io.r0ad.echobook.domain.outline.OutlineGenerator;
import io.r0ad.echobook.domain.outline.OutlineRepository;
import io.r0ad.echobook.domain.story.StoryRepository;
import io.r0ad.echobook.domain.user.UserRepository;
import io.r0ad.echobook.domain.user.AccountDataPurger;
import io.r0ad.echobook.domain.user.AccountDeletionRepository;
import io.r0ad.echobook.infrastructure.ai.AiProperties;
import io.r0ad.echobook.infrastructure.ai.ChatCompletionClient;
import io.r0ad.echobook.infrastructure.ai.LlmDraftGenerator;
import io.r0ad.echobook.infrastructure.ai.LlmMemoryExtractor;
import io.r0ad.echobook.infrastructure.ai.LlmReplyGenerator;
import io.r0ad.echobook.infrastructure.ai.OpenAiChatCompletionClient;
import io.r0ad.echobook.infrastructure.ai.StubReplyGenerator;
import io.r0ad.echobook.infrastructure.auth.BCryptPasswordHasher;
import io.r0ad.echobook.infrastructure.auth.JjwtTokenService;
import io.r0ad.echobook.infrastructure.render.PdfBoxPreviewRenderer;
import java.time.Clock;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.annotation.EnableScheduling;
import org.springframework.web.client.RestClient;

@Configuration
@EnableScheduling
@EnableConfigurationProperties({AiProperties.class, AuthProperties.class})
public class ApplicationConfig {

  @Bean
  public Clock clock() {
    return Clock.systemUTC();
  }

  @Bean
  public BookService bookService(
      BookRepository books,
      io.r0ad.echobook.domain.user.UserRepository users,
      Clock clock) {
    return new BookService(books, users, clock);
  }

  @Bean
  public io.r0ad.echobook.application.book.InviteService inviteService(
      BookRepository books,
      io.r0ad.echobook.domain.book.BookInviteRepository invites,
      Clock clock) {
    return new io.r0ad.echobook.application.book.InviteService(books, invites, clock);
  }

  @Bean
  public io.r0ad.echobook.application.book.BookDeletionService bookDeletionService(
      BookRepository books,
      io.r0ad.echobook.domain.asset.AssetRepository assets,
      io.r0ad.echobook.domain.asset.AssetStorage storage) {
    return new io.r0ad.echobook.application.book.BookDeletionService(books, assets, storage);
  }

  @Bean
  public io.r0ad.echobook.application.book.BookExportService bookExportService(
      BookService books,
      BookRepository bookRepository,
      io.r0ad.echobook.domain.story.StoryRepository stories,
      io.r0ad.echobook.domain.memory.MemoryRepository memories,
      io.r0ad.echobook.domain.draft.DraftRepository drafts,
      io.r0ad.echobook.domain.outline.OutlineRepository outlines,
      Clock clock) {
    return new io.r0ad.echobook.application.book.BookExportService(
        books, bookRepository, stories, memories, drafts, outlines, clock);
  }

  @Bean
  public io.r0ad.echobook.application.book.BookArchiveService bookArchiveService(
      io.r0ad.echobook.application.book.BookExportService exports,
      AssetService assets,
      AssetStorage storage) {
    return new io.r0ad.echobook.application.book.BookArchiveService(exports, assets, storage);
  }

  @Bean
  public io.r0ad.echobook.application.book.BookLifecycleService bookLifecycleService(
      BookRepository books,
      io.r0ad.echobook.application.book.BookDeletionService deletion,
      Clock clock) {
    return new io.r0ad.echobook.application.book.BookLifecycleService(books, deletion, clock);
  }

  @Bean
  public StoryService storyService(StoryRepository stories, BookService books, Clock clock) {
    return new StoryService(stories, books, clock);
  }

  @Bean
  public GuestCaptureService guestCaptureService(
      BookRepository books,
      GuestCaptureInviteRepository invites,
      StoryRepository stories,
      Clock clock) {
    return new GuestCaptureService(books, invites, stories, clock);
  }

  @Bean
  public ShareLinkService shareLinkService(
      BookService books, ShareLinkRepository links, Clock clock) {
    return new ShareLinkService(books, links, clock);
  }

  @Bean
  public AssetService assetService(
      AssetRepository assets, BookService books, AssetStorage storage, Clock clock) {
    return new AssetService(assets, books, storage, clock);
  }

  @Bean
  public RestClient.Builder restClientBuilder() {
    return RestClient.builder();
  }

  @Bean
  public ChatCompletionClient chatCompletionClient(
      AiProperties properties, RestClient.Builder builder) {
    return new OpenAiChatCompletionClient(properties, builder);
  }

  @Bean
  public ReplyGenerator replyGenerator(AiProperties properties, ChatCompletionClient client) {
    return properties.usable() ? new LlmReplyGenerator(properties, client) : new StubReplyGenerator();
  }

  @Bean
  public MemoryExtractor memoryExtractor(AiProperties properties, ChatCompletionClient client) {
    return properties.usable() ? new LlmMemoryExtractor(properties, client) : new RuleBasedMemoryExtractor();
  }

  @Bean
  public MemoryService memoryService(
      BookService books,
      StoryRepository stories,
      MemoryRepository memories,
      MemoryExtractor extractor,
      Clock clock) {
    return new MemoryService(books, stories, memories, extractor, clock);
  }

  @Bean
  public ConversationService conversationService(
      BookRepository books,
      StoryRepository stories,
      MemoryRepository memoryRepository,
      ConversationRepository conversations,
      ReplyGenerator generator,
      Clock clock) {
    return new ConversationService(books, stories, memoryRepository, conversations, generator, clock, 3);
  }

  @Bean
  public OutlineGenerator outlineGenerator() {
    return new KeywordOutlineThemeClassifier();
  }

  @Bean
  public OutlineService outlineService(
      BookRepository books,
      StoryRepository stories,
      OutlineRepository outlines,
      OutlineGenerator generator,
      Clock clock) {
    return new OutlineService(books, stories, outlines, generator, clock);
  }

  @Bean
  public DraftGenerator draftGenerator(AiProperties properties, RestClient.Builder builder) {
    return properties.usable()
        ? new LlmDraftGenerator(
            properties,
            new OpenAiChatCompletionClient(properties, builder, properties.getDraftTimeout()))
        : new StubDraftGenerator();
  }

  @Bean
  public PreviewRenderer previewRenderer() {
    return new PdfBoxPreviewRenderer();
  }

  @Bean
  public PreviewService previewService(
      BookRepository books,
      StoryRepository stories,
      OutlineRepository outlines,
      FinalSelectionService finals,
      PreviewRenderer renderer) {
    return new PreviewService(books, stories, outlines, finals, renderer);
  }

  @Bean
  public FinalSelectionService finalSelectionService(
      BookRepository books,
      StoryRepository stories,
      DraftRepository drafts,
      StoryConfirmationRepository confirmations,
      Clock clock) {
    return new FinalSelectionService(books, stories, drafts, confirmations, clock);
  }

  @Bean
  public PasswordHasher passwordHasher() {
    return new BCryptPasswordHasher();
  }

  @Bean
  public TokenService tokenService(AuthProperties properties, Clock clock) {
    return new JjwtTokenService(properties.getJwtSecret(), properties.getTokenTtl(), clock);
  }

  @Bean
  public AuditService auditService(AuditLogRepository repository, Clock clock) {
    return new AuditService(repository, clock);
  }

  @Bean
  public AuthService authService(
      UserRepository users,
      PasswordHasher hasher,
      TokenService tokens,
      AuditService audits,
      Clock clock) {
    return new AuthService(users, hasher, tokens, audits, clock);
  }

  @Bean
  public AccountDeletionService accountDeletionService(
      AccountDeletionRepository users,
      AccountDataPurger purger,
      AssetStorage storage,
      Clock clock) {
    return new AccountDeletionService(users, purger, storage, clock);
  }

  @Bean
  public DraftService draftService(
      BookRepository books,
      StoryRepository stories,
      DraftRepository drafts,
      DraftGenerator generator,
      Clock clock) {
    return new DraftService(books, stories, drafts, generator, clock);
  }
}
