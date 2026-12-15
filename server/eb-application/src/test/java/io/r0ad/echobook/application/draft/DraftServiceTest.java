package io.r0ad.echobook.application.draft;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import io.r0ad.echobook.application.book.InMemoryBookRepository;
import io.r0ad.echobook.application.story.InMemoryStoryRepository;
import io.r0ad.echobook.common.BusinessException;
import io.r0ad.echobook.common.ErrorCode;
import io.r0ad.echobook.domain.book.Book;
import io.r0ad.echobook.domain.book.BookMember;
import io.r0ad.echobook.domain.book.BookStatus;
import io.r0ad.echobook.domain.book.MemberRole;
import io.r0ad.echobook.domain.draft.DraftGenerator;
import io.r0ad.echobook.domain.draft.DraftParagraph;
import io.r0ad.echobook.domain.draft.DraftStatus;
import io.r0ad.echobook.domain.draft.DraftWithParagraphs;
import io.r0ad.echobook.domain.draft.GeneratedDraft;
import io.r0ad.echobook.domain.draft.GeneratedParagraph;
import io.r0ad.echobook.domain.story.Story;
import io.r0ad.echobook.domain.story.StoryStatus;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Arrays;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class DraftServiceTest {

  private static final Instant NOW = Instant.parse("2026-11-25T03:00:00Z");
  private static final String CONTENT =
      "小时候最难忘的事，是跟着父亲去城南电影院。那天下着小雨，我们提前到了。父亲买了两个肉包子。";
  private static final Clock CLOCK = Clock.fixed(NOW, ZoneOffset.UTC);

  private InMemoryBookRepository books;
  private InMemoryStoryRepository stories;
  private InMemoryDraftRepository drafts;
  private Story story;
  private DraftService service;

  @BeforeEach
  void setUp() {
    books = new InMemoryBookRepository();
    stories = new InMemoryStoryRepository();
    drafts = new InMemoryDraftRepository();
    Book book = new Book("b1", "我的一生", "", "", "u1", BookStatus.DRAFTING, NOW, NOW);
    books.save(book);
    books.addMember(new BookMember("b1", "u1", MemberRole.OWNER, NOW));
    story = new Story("s1", "b1", "u1", CONTENT, StoryStatus.DRAFT, CONTENT.length(), NOW, NOW);
    stories.save(story);
    service = new DraftService(books, stories, drafts, new StubDraftGenerator(), CLOCK);
  }

  @Test
  void memberCanGenerateFirstVersionWithExactQuotes() {
    DraftWithParagraphs result = service.generate("u1", "s1");

    assertThat(result.draft().version()).isEqualTo(1);
    assertThat(result.draft().status()).isEqualTo(DraftStatus.DRAFT);
    assertThat(result.paragraphs()).isNotEmpty();
    for (DraftParagraph paragraph : result.paragraphs()) {
      assertThat(CONTENT).contains(paragraph.sourceQuote());
      assertThat(paragraph.needsConfirmation()).isFalse();
    }
  }

  @Test
  void secondGenerationIncrementsVersionAndKeepsOldOne() {
    DraftWithParagraphs first = service.generate("u1", "s1");
    DraftWithParagraphs second = service.generate("u1", "s1");

    assertThat(second.draft().version()).isEqualTo(2);
    assertThat(service.get("u1", first.draft().id()).draft().version()).isEqualTo(1);
    assertThat(service.listVersions("u1", "s1")).hasSize(2);
    assertThat(service.listVersions("u1", "s1").get(0).version()).isEqualTo(2);
  }

  @Test
  void dropsParagraphsWhoseQuoteIsNotInStory() {
    DraftGenerator mixed =
        input ->
            new GeneratedDraft(
                "标题",
                List.of(
                    new GeneratedParagraph("编的细节。", "我没说过的原话", false),
                    new GeneratedParagraph("跟着父亲去城南电影院。", "跟着父亲去城南电影院", false)));
    DraftService svc = new DraftService(books, stories, drafts, mixed, CLOCK);

    DraftWithParagraphs result = svc.generate("u1", "s1");

    assertThat(result.paragraphs()).hasSize(1);
    assertThat(result.paragraphs().get(0).sourceQuote()).isEqualTo("跟着父亲去城南电影院");
  }

  @Test
  void failsWhenNoParagraphHasValidQuote() {
    DraftGenerator invalid =
        input ->
            new GeneratedDraft(
                "标题", List.of(new GeneratedParagraph("编的。", "不存在的话", false)));
    DraftService svc = new DraftService(books, stories, drafts, invalid, CLOCK);

    assertThatThrownBy(() -> svc.generate("u1", "s1"))
        .isInstanceOf(BusinessException.class)
        .extracting(e -> ((BusinessException) e).errorCode())
        .isEqualTo(ErrorCode.SERVICE_UNAVAILABLE);
  }

  @Test
  void marksNeedsConfirmationWithSuffix() {
    DraftGenerator uncertain =
        input ->
            new GeneratedDraft(
                "标题",
                List.of(
                    new GeneratedParagraph(
                        "父亲可能去过城南电影院。", "跟着父亲去城南电影院", true)));
    DraftService svc = new DraftService(books, stories, drafts, uncertain, CLOCK);

    DraftWithParagraphs result = svc.generate("u1", "s1");

    assertThat(result.paragraphs().get(0).text()).endsWith(DraftParagraph.CONFIRMATION_MARK);
    assertThat(result.paragraphs().get(0).needsConfirmation()).isTrue();
  }

  @Test
  void nonMemberGetsNotFound() {
    assertThatThrownBy(() -> service.generate("u2", "s1"))
        .isInstanceOf(BusinessException.class)
        .extracting(e -> ((BusinessException) e).errorCode())
        .isEqualTo(ErrorCode.NOT_FOUND);
  }

  @Test
  void reviseRejectsNonMemberEvenWhenBaseVersionIsStale() {
    DraftWithParagraphs base = service.generate("u1", "s1");

    assertReviseRejected(
        "u2",
        "b1",
        "s1",
        base.draft().id(),
        999,
        "我的标题",
        validParagraphs(),
        ErrorCode.NOT_FOUND);
  }

  @Test
  void reviseRejectsDraftOutsideBookAndMissingDraft() {
    DraftWithParagraphs base = service.generate("u1", "s1");

    assertReviseRejected(
        "u1", "b-other", "s1", base.draft().id(), 1, "我的标题", validParagraphs(),
        ErrorCode.NOT_FOUND);
    assertReviseRejected(
        "u1", "b1", "s1", "d-missing", 1, "我的标题", validParagraphs(),
        ErrorCode.NOT_FOUND);
  }

  @Test
  void reviseRejectsStaleOrFutureBaseVersionWithConflict() {
    DraftWithParagraphs base = service.generate("u1", "s1");

    assertReviseRejected(
        "u1", "b1", "s1", base.draft().id(), 0, "我的标题", validParagraphs(),
        ErrorCode.DRAFT_VERSION_CONFLICT);
    assertReviseRejected(
        "u1", "b1", "s1", base.draft().id(), 2, "我的标题", validParagraphs(),
        ErrorCode.DRAFT_VERSION_CONFLICT);
  }

  @Test
  void reviseRejectsInvalidTitle() {
    DraftWithParagraphs base = service.generate("u1", "s1");

    assertReviseRejected(
        "u1", "b1", "s1", base.draft().id(), 1, "   ", validParagraphs(),
        ErrorCode.VALIDATION_FAILED);
    assertReviseRejected(
        "u1", "b1", "s1", base.draft().id(), 1, "标".repeat(81), validParagraphs(),
        ErrorCode.VALIDATION_FAILED);
  }

  @Test
  void reviseRejectsNullOrEmptyParagraphList() {
    DraftWithParagraphs base = service.generate("u1", "s1");

    assertReviseRejected(
        "u1", "b1", "s1", base.draft().id(), 1, "我的标题", null,
        ErrorCode.VALIDATION_FAILED);
    assertReviseRejected(
        "u1", "b1", "s1", base.draft().id(), 1, "我的标题", List.of(),
        ErrorCode.VALIDATION_FAILED);
    assertReviseRejected(
        "u1", "b1", "s1", base.draft().id(), 1, "我的标题",
        Arrays.asList((ParagraphRevision) null), ErrorCode.VALIDATION_FAILED);
  }

  @Test
  void reviseRejectsBlankTextAndTextOverLimitAfterConfirmationNormalization() {
    DraftWithParagraphs base = service.generate("u1", "s1");
    String quote = "小时候最难忘的事，是跟着父亲去城南电影院。";

    assertReviseRejected(
        "u1", "b1", "s1", base.draft().id(), 1, "我的标题",
        List.of(new ParagraphRevision("   ", quote)), ErrorCode.VALIDATION_FAILED);
    assertReviseRejected(
        "u1", "b1", "s1", base.draft().id(), 1, "我的标题",
        List.of(new ParagraphRevision(null, quote)), ErrorCode.VALIDATION_FAILED);
    assertReviseRejected(
        "u1", "b1", "s1", base.draft().id(), 1, "我的标题",
        List.of(new ParagraphRevision("字".repeat(2001), quote)), ErrorCode.VALIDATION_FAILED);
    // 2000 字人工新增段会自动追加 [待确认]，规范化后为 2005 字，必须整笔拒绝。
    assertReviseRejected(
        "u1", "b1", "s1", base.draft().id(), 1, "我的标题",
        List.of(new ParagraphRevision("新".repeat(2000), quote)), ErrorCode.VALIDATION_FAILED);
  }

  @Test
  void reviseRejectsBlankTooLongOrUnverifiableSourceQuote() {
    DraftWithParagraphs base = service.generate("u1", "s1");

    assertReviseRejected(
        "u1", "b1", "s1", base.draft().id(), 1, "我的标题",
        List.of(new ParagraphRevision("正文", "   ")), ErrorCode.VALIDATION_FAILED);
    assertReviseRejected(
        "u1", "b1", "s1", base.draft().id(), 1, "我的标题",
        List.of(new ParagraphRevision("正文", null)), ErrorCode.VALIDATION_FAILED);
    assertReviseRejected(
        "u1", "b1", "s1", base.draft().id(), 1, "我的标题",
        List.of(new ParagraphRevision("正文", "引".repeat(1001))), ErrorCode.VALIDATION_FAILED);
    assertReviseRejected(
        "u1", "b1", "s1", base.draft().id(), 1, "我的标题",
        List.of(new ParagraphRevision("正文", "这句话不在讲述里")), ErrorCode.VALIDATION_FAILED);
  }

  @Test
  void reviseRejectsSourceQuoteWithDifferentCase() {
    Story english =
        new Story(
            "s2",
            "b1",
            "u1",
            "We went to the cinema.",
            StoryStatus.DRAFT,
            "We went to the cinema.".length(),
            NOW,
            NOW);
    stories.save(english);
    DraftWithParagraphs base = service.generate("u1", "s2");

    assertReviseRejected(
        "u1", "b1", "s2", base.draft().id(), 1, "我的标题",
        List.of(new ParagraphRevision("We went to the cinema.", "we went to the cinema.")),
        ErrorCode.VALIDATION_FAILED);
  }

  private List<ParagraphRevision> validParagraphs() {
    return List.of(
        new ParagraphRevision("我改写了第一段。", "小时候最难忘的事，是跟着父亲去城南电影院。"));
  }

  private void assertReviseRejected(
      String userId,
      String bookId,
      String storyId,
      String draftId,
      int baseVersion,
      String title,
      List<ParagraphRevision> paragraphs,
      ErrorCode expected) {
    int before = drafts.listByStory(storyId).size();
    DraftWithParagraphs original =
        drafts.findById(draftId).map(found -> service.get("u1", draftId)).orElse(null);

    assertThatThrownBy(
            () -> service.revise(userId, bookId, draftId, baseVersion, title, paragraphs))
        .isInstanceOf(BusinessException.class)
        .extracting(e -> ((BusinessException) e).errorCode())
        .isEqualTo(expected);

    assertThat(drafts.listByStory(storyId)).hasSize(before);
    if (original != null) {
      assertThat(service.get("u1", draftId)).isEqualTo(original);
    }
  }
}
