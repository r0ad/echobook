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
import io.r0ad.echobook.domain.draft.Draft;
import io.r0ad.echobook.domain.draft.DraftFact;
import io.r0ad.echobook.domain.draft.DraftGenerator;
import io.r0ad.echobook.domain.draft.DraftParagraph;
import io.r0ad.echobook.domain.draft.DraftStatus;
import io.r0ad.echobook.domain.draft.DraftWithParagraphs;
import io.r0ad.echobook.domain.draft.FactResolution;
import io.r0ad.echobook.domain.draft.GeneratedDraft;
import io.r0ad.echobook.domain.draft.GeneratedParagraph;
import io.r0ad.echobook.domain.draft.VerificationStatus;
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

  @Test
  void reviseCreatesNewManualVersionAndKeepsOldVersionUntouched() {
    seedDraft(
        "d1",
        1,
        List.of(
            oldParagraph(
                "p1", "d1", 1, "旧正文。", "跟着父亲去城南电影院", false)));
    DraftWithParagraphs original = service.get("u1", "d1");

    DraftWithParagraphs revised =
        service.revise(
            "u1",
            "b1",
            "d1",
            1,
            "  新标题  ",
            List.of(
                new ParagraphRevision(
                    "  我改写了第一段。  ",
                    " 小时候最难忘的事，是跟着父亲去城南电影院。 "),
                new ParagraphRevision("父亲买了两个肉包子。", "父亲买了两个肉包子")));

    assertThat(revised.draft().id()).isNotEqualTo("d1");
    assertThat(revised.draft().bookId()).isEqualTo("b1");
    assertThat(revised.draft().storyId()).isEqualTo("s1");
    assertThat(revised.draft().version()).isEqualTo(2);
    assertThat(revised.draft().title()).isEqualTo("新标题");
    assertThat(revised.draft().status()).isEqualTo(DraftStatus.DRAFT);
    assertThat(revised.draft().generatedBy()).isEqualTo("manual");
    assertThat(revised.draft().createdAt()).isEqualTo(NOW);
    assertThat(revised.paragraphs()).hasSize(2);
    DraftParagraph first = revised.paragraphs().get(0);
    DraftParagraph second = revised.paragraphs().get(1);
    assertThat(first.id()).isNotEqualTo("p1");
    assertThat(first.draftId()).isEqualTo(revised.draft().id());
    assertThat(first.orderNo()).isEqualTo(1);
    assertThat(first.text()).isEqualTo("我改写了第一段。[待确认]");
    assertThat(first.sourceQuote())
        .isEqualTo("小时候最难忘的事，是跟着父亲去城南电影院。");
    assertThat(first.needsConfirmation()).isTrue();
    assertThat(first.createdAt()).isEqualTo(NOW);
    assertThat(second.orderNo()).isEqualTo(2);
    assertThat(second.text()).isEqualTo("父亲买了两个肉包子。[待确认]");
    assertThat(second.sourceQuote()).isEqualTo("父亲买了两个肉包子");
    assertThat(second.needsConfirmation()).isTrue();

    assertThat(service.get("u1", "d1")).isEqualTo(original);
    assertThat(story.content()).isEqualTo(CONTENT);
    assertThat(drafts.listByStory("s1").stream().map(Draft::version)).containsExactly(2, 1);
  }

  @Test
  void reviseMarksOnlyMatchedOldSegmentsOnceAndAllowsReorderAndDelete() {
    seedDraft(
        "d1",
        1,
        List.of(
            oldParagraph(
                "p1",
                "d1",
                1,
                "小时候最难忘的事，是跟着父亲去城南电影院。",
                "小时候最难忘的事，是跟着父亲去城南电影院。",
                false),
            oldParagraph(
                "p2",
                "d1",
                2,
                "那天下着小雨，我们提前到了。[待确认]",
                "那天下着小雨，我们提前到了。",
                true),
            oldParagraph(
                "p3",
                "d1",
                3,
                "父亲买了两个肉包子。",
                "父亲买了两个肉包子。",
                false)));

    DraftWithParagraphs revised =
        service.revise(
            "u1",
            "b1",
            "d1",
            1,
            "重新编排",
            List.of(
                new ParagraphRevision(
                    "那天下着小雨，我们提前到了。[待确认]", "那天下着小雨，我们提前到了。"),
                new ParagraphRevision(
                    "小时候最难忘的事，是跟着父亲去城南电影院。",
                    "小时候最难忘的事，是跟着父亲去城南电影院。"),
                new ParagraphRevision(
                    "小时候最难忘的事，是跟着父亲去城南电影院。",
                    "小时候最难忘的事，是跟着父亲去城南电影院。")));

    assertThat(revised.paragraphs()).hasSize(3);
    assertThat(revised.paragraphs().stream().map(DraftParagraph::orderNo).toList())
        .containsExactly(1, 2, 3);
    DraftParagraph pendingFirst = revised.paragraphs().get(0);
    DraftParagraph originalConfirmed = revised.paragraphs().get(1);
    DraftParagraph extraCopy = revised.paragraphs().get(2);
    assertThat(pendingFirst.needsConfirmation()).isTrue();
    assertThat(pendingFirst.text().split(java.util.regex.Pattern.quote("[待确认]"), -1))
        .hasSize(2);
    assertThat(originalConfirmed.needsConfirmation()).isFalse();
    assertThat(originalConfirmed.text()).isEqualTo("小时候最难忘的事，是跟着父亲去城南电影院。");
    assertThat(extraCopy.needsConfirmation()).isTrue();
    assertThat(extraCopy.text()).isEqualTo("小时候最难忘的事，是跟着父亲去城南电影院。[待确认]");
  }

  @Test
  void reviseFlagsRewrittenNewOrQuoteChangedParagraphsAndNormalizesToOneMark() {
    seedDraft(
        "d1",
        1,
        List.of(
            oldParagraph(
                "p1",
                "d1",
                1,
                "父亲带我去了城南电影院。",
                "跟着父亲去城南电影院",
                false),
            oldParagraph(
                "p2",
                "d1",
                2,
                "那天下着小雨。[待确认]",
                "那天下着小雨",
                true)));

    DraftWithParagraphs revised =
        service.revise(
            "u1",
            "b1",
            "d1",
            1,
            "核对改动",
            List.of(
                new ParagraphRevision("父亲可能带我去了城南电影院。", "跟着父亲去城南电影院"),
                new ParagraphRevision(
                    "父亲也许带我去了城南电影院。[待确认][待确认]   ", "跟着父亲去城南电影院"),
                new ParagraphRevision("我们提前到了电影院。", "我们提前到了"),
                new ParagraphRevision("那天下着小雨。", "我们提前到了")));

    assertThat(revised.paragraphs()).allMatch(DraftParagraph::needsConfirmation);
    assertThat(revised.paragraphs().stream().map(DraftParagraph::text).toList())
        .containsExactly(
            "父亲可能带我去了城南电影院。[待确认]",
            "父亲也许带我去了城南电影院。[待确认]",
            "我们提前到了电影院。[待确认]",
            "那天下着小雨。[待确认]");
  }

  @Test
  void reviseAcceptsNewParagraphAtExactNormalizedLimit() {
    seedDraft(
        "d1",
        1,
        List.of(
            oldParagraph(
                "p1", "d1", 1, "旧正文。", "跟着父亲去城南电影院", false)));
    String textAtLimit = "父".repeat(1995);

    DraftWithParagraphs revised =
        service.revise(
            "u1",
            "b1",
            "d1",
            1,
            "边界标题",
            List.of(new ParagraphRevision(textAtLimit, "父亲买了两个肉包子")));

    assertThat(revised.paragraphs().get(0).needsConfirmation()).isTrue();
    assertThat(revised.paragraphs().get(0).text()).isEqualTo(textAtLimit + "[待确认]");
    assertThat(revised.paragraphs().get(0).text()).hasSize(DraftParagraph.MAX_TEXT_LENGTH);
  }

  @Test
  void reviseMapsAtomicSaveConflictToVersionConflictAndAllowsLatestBase() {
    seedDraft(
        "d1",
        1,
        List.of(
            oldParagraph(
                "p1", "d1", 1, "旧正文。", "跟着父亲去城南电影院", false)));
    Draft versionTwo = new Draft("d2", "b1", "s1", 2, "最新版", DraftStatus.DRAFT, "manual", NOW);
    drafts.save(
        versionTwo,
        List.of(
            oldParagraph(
                "p2", "d2", 1, "第二版正文。", "跟着父亲去城南电影院", false)));
    DraftWithParagraphs oldOne = service.get("u1", "d1");
    DraftWithParagraphs latest = service.get("u1", "d2");

    assertThatThrownBy(
            () ->
                service.revise(
                    "u1", "b1", "d1", 1, "试图改写旧版", validParagraphs()))
        .isInstanceOf(BusinessException.class)
        .extracting(e -> ((BusinessException) e).errorCode())
        .isEqualTo(ErrorCode.DRAFT_VERSION_CONFLICT);
    assertThat(service.get("u1", "d1")).isEqualTo(oldOne);
    assertThat(service.get("u1", "d2")).isEqualTo(latest);
    assertThat(drafts.listByStory("s1")).extracting(Draft::version).containsExactly(2, 1);

    DraftWithParagraphs revised =
        service.revise("u1", "b1", "d2", 2, "第三版", validParagraphs());
    assertThat(revised.draft().version()).isEqualTo(3);
    assertThat(revised.draft().generatedBy()).isEqualTo("manual");
    assertThat(service.get("u1", "d2")).isEqualTo(latest);
    assertThat(drafts.listByStory("s1")).extracting(Draft::version).containsExactly(3, 2, 1);
  }

  @Test
  void reviseChecksMembershipBeforeValidatingMissingBaseVersion() {
    seedDraft(
        "d1",
        1,
        List.of(oldParagraph("p1", "d1", 1, "旧正文。", "跟着父亲去城南电影院", false)));

    assertThatThrownBy(
            () -> service.revise("u1", "b1", "d1", null, "新标题", validParagraphs()))
        .isInstanceOf(BusinessException.class)
        .extracting(e -> ((BusinessException) e).errorCode())
        .isEqualTo(ErrorCode.VALIDATION_FAILED);
    assertThatThrownBy(
            () -> service.revise("outsider", "b1", "d1", null, "新标题", validParagraphs()))
        .isInstanceOf(BusinessException.class)
        .extracting(e -> ((BusinessException) e).errorCode())
        .isEqualTo(ErrorCode.NOT_FOUND);
    assertThatThrownBy(
            () -> service.revise("outsider", "b1", "missing", null, "新标题", validParagraphs()))
        .isInstanceOf(BusinessException.class)
        .extracting(e -> ((BusinessException) e).errorCode())
        .isEqualTo(ErrorCode.NOT_FOUND);
    assertThat(drafts.listByStory("s1")).extracting(Draft::version).containsExactly(1);
  }

  @Test
  void generatedDraftCarriesPendingFactsWithEvidence() {
    DraftWithParagraphs result = service.generate("u1", "s1");

    assertThat(result.pendingFacts()).isPositive();
    assertThat(result.checkedFacts()).isZero();
    assertThat(result.paragraphs())
        .allSatisfy(
            paragraph -> {
              assertThat(paragraph.facts())
                  .allSatisfy(
                      fact -> {
                        assertThat(fact.resolution()).isEqualTo(FactResolution.PENDING);
                        assertThat(fact.draftId()).isEqualTo(result.draft().id());
                        assertThat(fact.paragraphId()).isEqualTo(paragraph.id());
                        assertThat(fact.evidence()).isNotBlank();
                      });
              if (paragraph.facts().isEmpty()) {
                assertThat(paragraph.verificationStatus())
                    .isEqualTo(VerificationStatus.VERIFIED);
              } else {
                assertThat(paragraph.verificationStatus())
                    .isEqualTo(VerificationStatus.UNVERIFIED);
              }
            });
    assertThat(result.paragraphs()).anySatisfy(paragraph -> assertThat(paragraph.facts()).isNotEmpty());
    assertThat(result.paragraphs().stream().flatMap(p -> p.facts().stream()))
        .extracting(DraftFact::value)
        .contains("两个");
  }

  @Test
  void confirmFactAppendsVersionAndLeavesOldVersionUntouched() {
    DraftWithParagraphs generated = service.generate("u1", "s1");
    DraftFact target = generated.paragraphs().get(0).facts().get(0);
    int before = generated.pendingFacts();

    DraftWithParagraphs confirmed =
        service.resolveFact(
            "u1", generated.draft().id(), target.id(), "confirm", null, generated.draft().version());

    assertThat(confirmed.draft().version()).isEqualTo(generated.draft().version() + 1);
    assertThat(confirmed.draft().title()).isEqualTo(generated.draft().title());
    assertThat(confirmed.draft().generatedBy()).isEqualTo("manual");
    assertThat(confirmed.pendingFacts()).isEqualTo(before - 1);
    assertThat(confirmed.checkedFacts()).isEqualTo(1);
    DraftFact resolved = confirmed.paragraphs().get(0).facts().get(0);
    assertThat(resolved.id()).isNotEqualTo(target.id());
    assertThat(resolved.resolution()).isEqualTo(FactResolution.CONFIRMED);
    assertThat(resolved.resolvedBy()).isEqualTo("u1");
    assertThat(resolved.resolvedAt()).isEqualTo(NOW);
    assertThat(service.get("u1", generated.draft().id())).isEqualTo(generated);
    assertThat(generated.paragraphs().get(0).facts().get(0).resolution())
        .isEqualTo(FactResolution.PENDING);
  }

  @Test
  void correctingFactRechecksEditedParagraphAndMarksItPending() {
    DraftWithParagraphs generated = service.generate("u1", "s1");
    DraftParagraph original = generated.paragraphs().get(0);
    DraftFact target = original.facts().get(0);

    DraftWithParagraphs corrected =
        service.resolveFact(
            "u1",
            generated.draft().id(),
            target.id(),
            "correct",
            "后来我跟着父亲去了外地。",
            generated.draft().version());

    assertThat(corrected.draft().version()).isEqualTo(generated.draft().version() + 1);
    DraftParagraph changed = corrected.paragraphs().get(0);
    assertThat(changed.text()).isEqualTo("后来我跟着父亲去了外地。[待确认]");
    assertThat(changed.needsConfirmation()).isTrue();
    assertThat(changed.verificationStatus()).isEqualTo(VerificationStatus.UNVERIFIED);
    assertThat(changed.facts())
        .allSatisfy(
            fact -> {
              assertThat(fact.resolution()).isEqualTo(FactResolution.PENDING);
              assertThat(fact.status()).isEqualTo(io.r0ad.echobook.domain.draft.FactStatus.UNSUPPORTED);
            });
    assertThat(service.get("u1", generated.draft().id()).paragraphs().get(0).text())
        .isEqualTo(original.text());
  }

  @Test
  void removingFactRemovesItsParagraphAndRejectsRemovingLastParagraph() {
    DraftWithParagraphs generated = service.generate("u1", "s1");
    assertThat(generated.paragraphs()).hasSizeGreaterThan(1);
    DraftFact target = generated.paragraphs().get(0).facts().get(0);

    DraftWithParagraphs removed =
        service.resolveFact(
            "u1", generated.draft().id(), target.id(), "remove", null, generated.draft().version());
    assertThat(removed.paragraphs())
        .noneMatch(paragraph -> paragraph.text().equals(generated.paragraphs().get(0).text()));
    assertThat(removed.paragraphs()).hasSize(generated.paragraphs().size() - 1);
    assertThat(service.get("u1", generated.draft().id())).isEqualTo(generated);

    DraftParagraph factParagraph =
        removed.paragraphs().stream()
            .filter(paragraph -> !paragraph.facts().isEmpty())
            .findFirst()
            .orElseThrow();
    DraftWithParagraphs single =
        service.revise(
            "u1",
            "b1",
            removed.draft().id(),
            removed.draft().version(),
            removed.draft().title(),
            List.of(
                new ParagraphRevision(
                    factParagraph.text(), factParagraph.sourceQuote())));
    String onlyId = single.paragraphs().get(0).facts().get(0).id();
    assertThatThrownBy(
            () -> service.resolveFact("u1", single.draft().id(), onlyId, "remove", null, single.draft().version()))
        .isInstanceOf(BusinessException.class)
        .extracting(e -> ((BusinessException) e).errorCode())
        .isEqualTo(ErrorCode.VALIDATION_FAILED);
  }

  @Test
  void resolveFactRejectsStaleBaseInvalidActionAndNonMemberWithoutWriting() {
    DraftWithParagraphs generated = service.generate("u1", "s1");
    DraftFact target = generated.paragraphs().get(0).facts().get(0);
    int versions = drafts.listByStory("s1").size();

    assertThatThrownBy(
            () ->
                service.resolveFact(
                    "u1", generated.draft().id(), target.id(), "confirm", null, 99))
        .isInstanceOf(BusinessException.class)
        .extracting(e -> ((BusinessException) e).errorCode())
        .isEqualTo(ErrorCode.DRAFT_VERSION_CONFLICT);
    assertThatThrownBy(
            () ->
                service.resolveFact(
                    "u1", generated.draft().id(), target.id(), "archive", null, 1))
        .isInstanceOf(BusinessException.class)
        .extracting(e -> ((BusinessException) e).errorCode())
        .isEqualTo(ErrorCode.VALIDATION_FAILED);
    assertThatThrownBy(
            () ->
                service.resolveFact(
                    "outsider", generated.draft().id(), target.id(), "confirm", null, 1))
        .isInstanceOf(BusinessException.class)
        .extracting(e -> ((BusinessException) e).errorCode())
        .isEqualTo(ErrorCode.NOT_FOUND);
    assertThat(drafts.listByStory("s1")).hasSize(versions);
  }

  @Test
  void confirmingEveryFactMarksParagraphVerified() {
    DraftWithParagraphs current = service.generate("u1", "s1");
    while (current.pendingFacts() > 0) {
      DraftFact target =
          current.paragraphs().stream()
              .flatMap(paragraph -> paragraph.facts().stream())
              .filter(fact -> fact.resolution() == FactResolution.PENDING)
              .findFirst()
              .orElseThrow();
      current =
          service.resolveFact(
              "u1", current.draft().id(), target.id(), "confirm", null, current.draft().version());
    }

    assertThat(current.checkedFacts()).isPositive();
    assertThat(current.paragraphs())
        .allSatisfy(
            paragraph ->
                assertThat(paragraph.verificationStatus())
                    .isEqualTo(VerificationStatus.VERIFIED));
  }

  private static String originalTextOf(DraftWithParagraphs draft, int index) {
    return draft.paragraphs().get(index).text();
  }

  private static String originalQuoteOf(DraftWithParagraphs draft, int index) {
    return draft.paragraphs().get(index).sourceQuote();
  }

  private void seedDraft(String draftId, int version, List<DraftParagraph> paragraphs) {
    Draft draft =
        new Draft(
            draftId,
            "b1",
            "s1",
            version,
            "旧标题",
            DraftStatus.DRAFT,
            "stub",
            NOW.minusSeconds(60));
    drafts.save(draft, paragraphs);
  }

  private static DraftParagraph oldParagraph(
      String id,
      String draftId,
      int orderNo,
      String text,
      String sourceQuote,
      boolean needsConfirmation) {
    return DraftParagraph.of(
        id, draftId, orderNo, text, sourceQuote, needsConfirmation, NOW.minusSeconds(60));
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
