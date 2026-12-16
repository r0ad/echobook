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
import io.r0ad.echobook.domain.draft.DraftParagraph;
import io.r0ad.echobook.domain.draft.DraftStatus;
import io.r0ad.echobook.domain.draft.FactResolution;
import io.r0ad.echobook.domain.draft.FactStatus;
import io.r0ad.echobook.domain.draft.FactType;
import io.r0ad.echobook.domain.draft.FinalSource;
import io.r0ad.echobook.domain.draft.FinalStatus;
import io.r0ad.echobook.domain.draft.StoryConfirmation;
import io.r0ad.echobook.domain.draft.StoryConfirmationRepository;
import io.r0ad.echobook.domain.draft.VerificationStatus;
import io.r0ad.echobook.domain.story.Story;
import io.r0ad.echobook.domain.story.StoryStatus;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class FinalSelectionServiceTest {

  private static final Instant NOW = Instant.parse("2026-12-15T04:00:00Z");
  private static final Clock CLOCK = Clock.fixed(NOW, ZoneOffset.UTC);
  private static final String CONTENT =
      "小时候最难忘的事，是跟着父亲去城南电影院。那天下着小雨，我们提前到了。父亲买了两个肉包子。";

  private InMemoryBookRepository books;
  private InMemoryStoryRepository stories;
  private InMemoryDraftRepository drafts;
  private InMemoryStoryConfirmationRepository confirmations;
  private FinalSelectionService service;

  @BeforeEach
  void setUp() {
    books = new InMemoryBookRepository();
    stories = new InMemoryStoryRepository();
    drafts = new InMemoryDraftRepository();
    confirmations = new InMemoryStoryConfirmationRepository();

    books.save(new Book("b1", "我的一生", "", "", "u1", BookStatus.DRAFTING, NOW, NOW));
    books.addMember(new BookMember("b1", "u1", MemberRole.OWNER, NOW));
    books.save(new Book("b2", "他人的书", "", "", "u2", BookStatus.DRAFTING, NOW, NOW));
    books.addMember(new BookMember("b2", "u2", MemberRole.OWNER, NOW));
    stories.save(story("s1", "b1", "u1"));
    stories.save(story("s2", "b1", "u1"));
    stories.save(story("s3", "b2", "u2"));

    seedDraft("d1", "b1", "s1", 1, "父亲带我去城南电影院", 2);
    seedDraft("d2", "b1", "s1", 2, "父亲和我", 3);
    seedDraft("d-empty", "b1", "s1", 3, "空稿", 0);
    seedDraft("d-sibling", "b1", "s2", 1, "另一篇讲述的成稿", 1);
    seedDraft("d-foreign", "b2", "s3", 1, "他人书的成稿", 1);
    service = new FinalSelectionService(books, stories, drafts, confirmations, CLOCK);
  }

  @Test
  void confirmDraftCreatesFirstRevisionWithClockMetadata() {
    FinalStatus status = service.confirm("u1", "b1", "s1", "DRAFT", "d1");

    assertThat(status.storyId()).isEqualTo("s1");
    assertThat(status.confirmed()).isTrue();
    assertThat(status.source()).isEqualTo(FinalSource.DRAFT);
    assertThat(status.draftId()).isEqualTo("d1");
    assertThat(status.draftVersion()).isEqualTo(1);
    assertThat(status.revision()).isEqualTo(1);
    assertThat(status.confirmedBy()).isEqualTo("u1");
    assertThat(status.confirmedAt()).isEqualTo(NOW);
    assertThat(confirmations.all()).hasSize(1);
    StoryConfirmation saved = confirmations.all().get(0);
    assertThat(saved.id()).isNotBlank();
    assertThat(saved.bookId()).isEqualTo("b1");
    assertThat(saved.storyId()).isEqualTo("s1");
    assertThat(saved.revision()).isEqualTo(1);
    assertThat(saved.source()).isEqualTo(FinalSource.DRAFT);
    assertThat(saved.draftId()).isEqualTo("d1");
    assertThat(saved.confirmedBy()).isEqualTo("u1");
    assertThat(saved.confirmedAt()).isEqualTo(NOW);
  }

  @Test
  void confirmOriginalStoresNullDraftIdAndNormalizesBlankDraftId() {
    FinalStatus status = service.confirm("u1", "b1", "s1", "ORIGINAL", "   ");

    assertThat(status.confirmed()).isTrue();
    assertThat(status.source()).isEqualTo(FinalSource.ORIGINAL);
    assertThat(status.draftId()).isNull();
    assertThat(status.draftVersion()).isNull();
    assertThat(status.revision()).isEqualTo(1);
    assertThat(status.confirmedBy()).isEqualTo("u1");
    assertThat(status.confirmedAt()).isEqualTo(NOW);
    assertThat(confirmations.all()).hasSize(1);
    assertThat(confirmations.all().get(0).draftId()).isNull();
  }

  @Test
  void repeatingSameChoiceIsIdempotent() {
    FinalStatus first = service.confirm("u1", "b1", "s1", "DRAFT", "d1");
    FinalStatus second = service.confirm("u1", "b1", "s1", "DRAFT", "d1");

    assertThat(second).isEqualTo(first);
    assertThat(confirmations.all()).hasSize(1);

    FinalStatus original = service.confirm("u1", "b1", "s1", "ORIGINAL", null);
    FinalStatus repeatedOriginal =
        service.confirm("u1", "b1", "s1", "ORIGINAL", " ");
    assertThat(repeatedOriginal).isEqualTo(original);
    assertThat(confirmations.all()).hasSize(2);
  }

  @Test
  void switchingChoicesAppendsRevisionsAndPreservesHistory() {
    FinalStatus draftOne = service.confirm("u1", "b1", "s1", "DRAFT", "d1");
    FinalStatus original = service.confirm("u1", "b1", "s1", "ORIGINAL", null);
    FinalStatus draftAgain = service.confirm("u1", "b1", "s1", "DRAFT", "d1");

    assertThat(draftOne.revision()).isEqualTo(1);
    assertThat(original.revision()).isEqualTo(2);
    assertThat(draftAgain.revision()).isEqualTo(3);
    assertThat(confirmations.all())
        .extracting(StoryConfirmation::revision, StoryConfirmation::source, StoryConfirmation::draftId)
        .containsExactly(
            org.assertj.core.groups.Tuple.tuple(1, FinalSource.DRAFT, "d1"),
            org.assertj.core.groups.Tuple.tuple(2, FinalSource.ORIGINAL, null),
            org.assertj.core.groups.Tuple.tuple(3, FinalSource.DRAFT, "d1"));
    assertThat(confirmations.all().get(0))
        .isEqualTo(
            new StoryConfirmation(
                confirmations.all().get(0).id(), "b1", "s1", 1, FinalSource.DRAFT, "d1", "u1", NOW));
  }

  @Test
  void confirmingOlderVersionDoesNotChangeWhenNewerDraftExists() {
    FinalStatus draftOne = service.confirm("u1", "b1", "s1", "DRAFT", "d1");
    FinalStatus repeated = service.confirm("u1", "b1", "s1", "DRAFT", "d1");
    assertThat(repeated).isEqualTo(draftOne);
    assertThat(confirmations.all()).hasSize(1);

    FinalStatus draftTwo = service.confirm("u1", "b1", "s1", "DRAFT", "d2");
    assertThat(draftTwo.revision()).isEqualTo(2);
    assertThat(draftTwo.draftVersion()).isEqualTo(2);
    assertThat(confirmations.all())
        .extracting(StoryConfirmation::revision, StoryConfirmation::draftId)
        .containsExactly(
            org.assertj.core.groups.Tuple.tuple(1, "d1"),
            org.assertj.core.groups.Tuple.tuple(2, "d2"));
    assertThat(confirmations.all().get(0).draftId()).isEqualTo("d1");
    assertThat(confirmations.all().get(0).revision()).isEqualTo(1);
  }

  @Test
  void retriesOnAppendConflictUntilSuccessWithoutOverwritingConcurrentRevisions() {
    AtomicInteger attempts = new AtomicInteger();
    List<StoryConfirmation> rivalRows =
        List.of(
            new StoryConfirmation(
                "rival-1", "b1", "s1", 1, FinalSource.ORIGINAL, null, "rival", NOW.plusSeconds(1)),
            new StoryConfirmation(
                "rival-2", "b1", "s1", 2, FinalSource.ORIGINAL, null, "rival", NOW.plusSeconds(2)));
    StoryConfirmationRepository racing =
        new StoryConfirmationRepository() {
          @Override
          public Optional<StoryConfirmation> findLatestByStory(String storyId) {
            return confirmations.findLatestByStory(storyId);
          }

          @Override
          public List<StoryConfirmation> findLatestByBookId(String bookId) {
            return confirmations.findLatestByBookId(bookId);
          }

          @Override
          public boolean appendIfAbsent(StoryConfirmation confirmation) {
            int attempt = attempts.incrementAndGet();
            if (attempt <= 2) {
              assertThat(confirmation.revision()).isEqualTo(attempt);
              assertThat(confirmations.appendIfAbsent(rivalRows.get(attempt - 1))).isTrue();
              return false;
            }
            return confirmations.appendIfAbsent(confirmation);
          }
        };
    FinalSelectionService racingService =
        new FinalSelectionService(books, stories, drafts, racing, CLOCK);

    FinalStatus status = racingService.confirm("u1", "b1", "s1", "DRAFT", "d1");

    assertThat(attempts.get()).isEqualTo(3);
    assertThat(status.revision()).isEqualTo(3);
    assertThat(status.source()).isEqualTo(FinalSource.DRAFT);
    assertThat(status.draftId()).isEqualTo("d1");
    assertThat(status.confirmedBy()).isEqualTo("u1");
    assertThat(confirmations.all()).hasSize(3);
    assertThat(confirmations.all().get(0)).isEqualTo(rivalRows.get(0));
    assertThat(confirmations.all().get(1)).isEqualTo(rivalRows.get(1));
    StoryConfirmation winner = confirmations.all().get(2);
    assertThat(winner.revision()).isEqualTo(3);
    assertThat(winner.confirmedBy()).isEqualTo("u1");
    assertThat(winner.draftId()).isEqualTo("d1");
    assertThat(confirmations.findLatestByStory("s1")).contains(winner);
  }

  @Test
  void rejectsMissingSourceAndInvalidDraftIdCombinations() {
    assertRejected(
        () -> service.confirm("u1", "b1", "s1", null, null), ErrorCode.VALIDATION_FAILED);
    assertRejected(
        () -> service.confirm("u1", "b1", "s1", "", null), ErrorCode.VALIDATION_FAILED);
    assertRejected(
        () -> service.confirm("u1", "b1", "s1", "   ", null), ErrorCode.VALIDATION_FAILED);
    assertRejected(
        () -> service.confirm("u1", "b1", "s1", "UNKNOWN", null), ErrorCode.VALIDATION_FAILED);
    assertRejected(
        () -> service.confirm("u1", "b1", "s1", "ORIGINAL", "d1"),
        ErrorCode.VALIDATION_FAILED);
    assertRejected(
        () -> service.confirm("u1", "b1", "s1", "DRAFT", null),
        ErrorCode.VALIDATION_FAILED);
    assertRejected(
        () -> service.confirm("u1", "b1", "s1", "DRAFT", "   "),
        ErrorCode.VALIDATION_FAILED);
    assertThat(confirmations.all()).isEmpty();
  }

  @Test
  void rejectsNonMemberAndUnknownOrForeignStoryWithNotFound() {
    assertRejected(
        () -> service.confirm("u2", "b1", "s1", "DRAFT", "d1"), ErrorCode.NOT_FOUND);
    assertRejected(
        () -> service.confirm("u2", "b1", "s1", "ORIGINAL", null), ErrorCode.NOT_FOUND);
    assertRejected(
        () -> service.confirm("u2", "b1", "s1", "NOT_A_SOURCE", "foreign-draft"),
        ErrorCode.NOT_FOUND);
    assertRejected(
        () -> service.confirm("u2", "b1", "s1", null, null), ErrorCode.NOT_FOUND);
    assertRejected(
        () -> service.confirm("u1", "missing-book", "s1", "ORIGINAL", null),
        ErrorCode.NOT_FOUND);
    assertRejected(
        () -> service.confirm("u1", "b1", "missing-story", "ORIGINAL", null),
        ErrorCode.NOT_FOUND);
    assertRejected(
        () -> service.confirm("u1", "b1", "s3", "ORIGINAL", null), ErrorCode.NOT_FOUND);
    assertThat(confirmations.all()).isEmpty();
  }

  @Test
  void rejectsMissingForeignOrEmptyDraftWithNotFound() {
    assertRejected(
        () -> service.confirm("u1", "b1", "s1", "DRAFT", "missing-draft"),
        ErrorCode.NOT_FOUND);
    assertRejected(
        () -> service.confirm("u1", "b1", "s1", "DRAFT", "d-sibling"),
        ErrorCode.NOT_FOUND);
    assertRejected(
        () -> service.confirm("u1", "b1", "s1", "DRAFT", "d-foreign"),
        ErrorCode.NOT_FOUND);
    assertRejected(
        () -> service.confirm("u1", "b1", "s1", "DRAFT", "d-empty"),
        ErrorCode.NOT_FOUND);
    assertThat(confirmations.all()).isEmpty();
  }

  @Test
  void listReturnsEveryStoryInStoryOrderWithUnconfirmedDefaults() {
    List<FinalStatus> listed = service.list("u1", "b1");

    assertThat(listed)
        .containsExactly(FinalStatus.unconfirmed("s1"), FinalStatus.unconfirmed("s2"));
    assertThat(listed).allSatisfy(status -> {
      assertThat(status.confirmed()).isFalse();
      assertThat(status.source()).isNull();
      assertThat(status.draftId()).isNull();
      assertThat(status.draftVersion()).isNull();
      assertThat(status.revision()).isZero();
      assertThat(status.confirmedBy()).isNull();
      assertThat(status.confirmedAt()).isNull();
    });
    assertThat(confirmations.all()).isEmpty();
  }

  @Test
  void listReturnsLatestConfirmedStateForEachStoryInStoryOrder() {
    service.confirm("u1", "b1", "s2", "ORIGINAL", null);
    service.confirm("u1", "b1", "s1", "DRAFT", "d1");
    List<StoryConfirmation> before = confirmations.all();

    List<FinalStatus> listed = service.list("u1", "b1");

    assertThat(listed)
        .extracting(
            FinalStatus::storyId,
            FinalStatus::confirmed,
            FinalStatus::source,
            FinalStatus::draftId,
            FinalStatus::draftVersion,
            FinalStatus::revision,
            FinalStatus::confirmedBy,
            FinalStatus::confirmedAt)
        .containsExactly(
            org.assertj.core.groups.Tuple.tuple(
                "s1", true, FinalSource.DRAFT, "d1", 1, 1, "u1", NOW),
            org.assertj.core.groups.Tuple.tuple(
                "s2", true, FinalSource.ORIGINAL, null, null, 1, "u1", NOW));
    assertThat(confirmations.all()).isEqualTo(before);
  }

  @Test
  void newlySavedDraftDoesNotReplaceAnEstablishedFinalChoice() {
    service.confirm("u1", "b1", "s1", "DRAFT", "d1");
    seedDraft("d-later", "b1", "s1", 4, "后写的版本", 2);
    List<StoryConfirmation> before = confirmations.all();
    Story story = stories.findById("s1").orElseThrow();

    FinalStatus status = service.list("u1", "b1").get(0);
    ResolvedFinal resolved = service.resolveForPreview(story);

    assertThat(status.confirmed()).isTrue();
    assertThat(status.source()).isEqualTo(FinalSource.DRAFT);
    assertThat(status.draftId()).isEqualTo("d1");
    assertThat(status.draftVersion()).isEqualTo(1);
    assertThat(status.revision()).isEqualTo(1);
    assertThat(resolved)
        .isEqualTo(
            new ResolvedFinal(
                "父亲带我去城南电影院",
                List.of("第1段正文。", "第2段正文。"),
                true,
                FinalSource.DRAFT,
                "d1",
                1,
                1));
    assertThat(confirmations.all()).isEqualTo(before);
  }

  @Test
  void resolvesUnconfirmedAndOriginalStoriesFromOriginalTextReadOnly() {
    Story story = stories.findById("s1").orElseThrow();
    ResolvedFinal unconfirmed = service.resolveForPreview(story);

    assertThat(unconfirmed)
        .isEqualTo(
            new ResolvedFinal(
                "小时候最难忘的事，是跟着父亲去城南电影院",
                List.of(CONTENT),
                false,
                null,
                null,
                null,
                0));
    assertThat(confirmations.all()).isEmpty();

    service.confirm("u1", "b1", "s1", "ORIGINAL", null);
    List<StoryConfirmation> before = confirmations.all();
    ResolvedFinal original = service.resolveForPreview(story);

    assertThat(original)
        .isEqualTo(
            new ResolvedFinal(
                "小时候最难忘的事，是跟着父亲去城南电影院",
                List.of(CONTENT),
                true,
                FinalSource.ORIGINAL,
                null,
                null,
                1));
    assertThat(confirmations.all()).isEqualTo(before);
    assertThat(story.content()).isEqualTo(CONTENT);
  }

  @Test
  void resolvesOriginalNewlinesAsOneParagraphAndTruncatesLongTitle() {
    String content =
        "一二三四五六七八九十一二三四五六七八九十一二三四五六七八九十\n第二行正文。";
    stories.save(story("s-newline", "b1", "u1", content));
    Story story = stories.findById("s-newline").orElseThrow();
    service.confirm("u1", "b1", "s-newline", "ORIGINAL", null);

    ResolvedFinal resolved = service.resolveForPreview(story);

    assertThat(resolved.title()).isEqualTo("一二三四五六七八九十一二三四五六七八九十一二三四");
    assertThat(resolved.title()).hasSize(24);
    assertThat(resolved.paragraphs()).containsExactly(content);
    assertThat(resolved.paragraphs()).hasSize(1);
    assertThat(resolved.confirmed()).isTrue();
  }

  @Test
  void resolvesSelectedDraftTitleAndParagraphsInOrder() {
    seedDraft(
        "d-shuffled",
        "b1",
        "s1",
        4,
        "父亲和我",
        List.of(
            DraftParagraph.of("p3", "d-shuffled", 3, "第三段。", "跟着父亲", false, NOW),
            DraftParagraph.of("p1", "d-shuffled", 1, "第一段。", "跟着父亲", false, NOW),
            DraftParagraph.of("p2", "d-shuffled", 2, "第二段。", "跟着父亲", false, NOW)));
    service.confirm("u1", "b1", "s1", "DRAFT", "d-shuffled");
    Story story = stories.findById("s1").orElseThrow();
    List<StoryConfirmation> before = confirmations.all();

    ResolvedFinal resolved = service.resolveForPreview(story);

    assertThat(resolved)
        .isEqualTo(
            new ResolvedFinal(
                "父亲和我",
                List.of("第一段。", "第二段。", "第三段。"),
                true,
                FinalSource.DRAFT,
                "d-shuffled",
                4,
                1));
    assertThat(confirmations.all()).isEqualTo(before);
  }

  @Test
  void badDraftReferencesAreReportedByListAndRejectedByPreviewResolution() {
    seedDraft("d-wrong-book", "b2", "s3", 1, "书外成稿", 1);
    Story story = stories.findById("s1").orElseThrow();
    List<String> badDraftIds = List.of("missing-draft", "d-wrong-book", "d-sibling", "d-empty");

    for (int index = 0; index < badDraftIds.size(); index++) {
      String draftId = badDraftIds.get(index);
      int revision = index + 1;
      StoryConfirmation bad =
          new StoryConfirmation(
              "bad-" + index,
              "b1",
              "s1",
              revision,
              FinalSource.DRAFT,
              draftId,
              "u1",
              NOW);
      assertThat(confirmations.appendIfAbsent(bad)).isTrue();

      List<FinalStatus> listed = service.list("u1", "b1");
      FinalStatus status = listed.get(0);
      assertThat(listed).hasSize(2);
      assertThat(listed.get(1)).isEqualTo(FinalStatus.unconfirmed("s2"));
      assertThat(status.storyId()).isEqualTo("s1");
      assertThat(status.confirmed()).isFalse();
      assertThat(status.source()).isEqualTo(FinalSource.DRAFT);
      assertThat(status.draftId()).isEqualTo(draftId);
      assertThat(status.draftVersion()).isNull();
      assertThat(status.revision()).isEqualTo(revision);
      assertThat(status.confirmedBy()).isEqualTo("u1");
      assertThat(status.confirmedAt()).isEqualTo(NOW);

      assertThatThrownBy(() -> service.resolveForPreview(story))
          .isInstanceOf(BusinessException.class)
          .hasMessage("已确认的成稿暂不可用，请重新确认")
          .extracting(error -> ((BusinessException) error).errorCode())
          .isEqualTo(ErrorCode.FINAL_DRAFT_UNAVAILABLE);
    }
    assertThat(confirmations.all()).hasSize(badDraftIds.size());
  }

  @Test
  void listRejectsNonMembersAndUnknownBooksWithoutWriting() {
    assertRejected(() -> service.list("u2", "b1"), ErrorCode.NOT_FOUND);
    assertRejected(() -> service.list("u1", "missing-book"), ErrorCode.NOT_FOUND);
    assertThat(confirmations.all()).isEmpty();
  }

  @Test
  void resolvedFinalDefensivelyCopiesParagraphsIntoAnImmutableList() {
    List<String> source = new ArrayList<>(List.of("第一段。", "第二段。"));

    ResolvedFinal resolved =
        new ResolvedFinal("标题", source, true, FinalSource.DRAFT, "d1", 1, 1);
    source.add("外部追加");

    assertThat(resolved.paragraphs()).containsExactly("第一段。", "第二段。");
    assertThatThrownBy(() -> resolved.paragraphs().add("外部追加"))
        .isInstanceOf(UnsupportedOperationException.class);
  }

  @Test
  void confirmDraftRejectsPendingFactsWithoutAppendingConfirmation() {
    seedPendingFactDraft("d-pending", 4);

    assertRejected(
        () -> service.confirm("u1", "b1", "s1", "DRAFT", "d-pending"),
        ErrorCode.FACT_UNVERIFIED_PENDING);
    assertThat(confirmations.findLatestByStory("s1")).isEmpty();
    assertThat(confirmations.findLatestByBookId("b1")).isEmpty();
  }

  @Test
  void previewResolutionRejectsAlreadyConfirmedDraftWithPendingFacts() {
    seedPendingFactDraft("d-pending", 4);
    confirmations.appendIfAbsent(
        new StoryConfirmation(
            "c-pending",
            "b1",
            "s1",
            1,
            FinalSource.DRAFT,
            "d-pending",
            "u1",
            NOW.minusSeconds(30)));

    assertRejected(
        () -> service.resolveForPreview(stories.findById("s1").orElseThrow()),
        ErrorCode.FACT_UNVERIFIED_PENDING);
  }

  @Test
  void confirmDraftWithOnlyConfirmedFactsSucceeds() {
    DraftParagraph checked =
        DraftParagraph.of(
            "p-checked",
            "d-checked",
            1,
            "父亲买了两个肉包子。",
            "父亲买了两个肉包子。",
            false,
            NOW.minusSeconds(60),
            VerificationStatus.VERIFIED,
            List.of(
                new DraftFact(
                    "f-checked",
                    "d-checked",
                    "p-checked",
                    1,
                    FactType.NUMBER,
                    "两个",
                    FactStatus.SUPPORTED,
                    "父亲买了两个肉包子。",
                    FactResolution.CONFIRMED,
                    "u1",
                    NOW.minusSeconds(30))));
    seedDraft("d-checked", "b1", "s1", 5, "核对过的成稿", List.of(checked));

    FinalStatus status = service.confirm("u1", "b1", "s1", "DRAFT", "d-checked");

    assertThat(status.confirmed()).isTrue();
    assertThat(status.draftId()).isEqualTo("d-checked");
    assertThat(confirmations.findLatestByStory("s1")).isPresent();
  }

  private void seedPendingFactDraft(String draftId, int version) {
    DraftParagraph pending =
        DraftParagraph.of(
            draftId + "-p1",
            draftId,
            1,
            "父亲买了两个肉包子。",
            "父亲买了两个肉包子。",
            false,
            NOW.minusSeconds(60),
            VerificationStatus.UNVERIFIED,
            List.of(
                new DraftFact(
                    draftId + "-f1",
                    draftId,
                    draftId + "-p1",
                    1,
                    FactType.NUMBER,
                    "两个",
                    FactStatus.SUPPORTED,
                    "父亲买了两个肉包子。",
                    FactResolution.PENDING,
                    null,
                    null)));
    seedDraft(draftId, "b1", "s1", version, "待核对成稿", List.of(pending));
  }

  private void seedDraft(
      String draftId, String bookId, String storyId, int version, String title, int paragraphCount) {
    Draft draft =
        new Draft(
            draftId,
            bookId,
            storyId,
            version,
            title,
            DraftStatus.DRAFT,
            version == 1 ? "stub" : "manual",
            NOW.minusSeconds(60));
    List<DraftParagraph> paragraphs = new ArrayList<>();
    for (int index = 1; index <= paragraphCount; index++) {
      paragraphs.add(
          DraftParagraph.of(
              draftId + "-p" + index,
              draftId,
              index,
              "第" + index + "段正文。",
              "跟着父亲去城南电影院",
              false,
              NOW.minusSeconds(60)));
    }
    drafts.save(draft, paragraphs);
  }

  private void seedDraft(
      String draftId,
      String bookId,
      String storyId,
      int version,
      String title,
      List<DraftParagraph> paragraphs) {
    Draft draft =
        new Draft(
            draftId,
            bookId,
            storyId,
            version,
            title,
            DraftStatus.DRAFT,
            "manual",
            NOW.minusSeconds(60));
    drafts.save(draft, paragraphs);
  }

  private static Story story(String id, String bookId, String authorId) {
    return story(id, bookId, authorId, CONTENT);
  }

  private static Story story(String id, String bookId, String authorId, String content) {
    return new Story(
        id, bookId, authorId, content, StoryStatus.DRAFT, content.length(), NOW, NOW);
  }

  private static void assertRejected(Runnable action, ErrorCode expected) {
    assertThatThrownBy(action::run)
        .isInstanceOf(BusinessException.class)
        .extracting(error -> ((BusinessException) error).errorCode())
        .isEqualTo(expected);
  }
}
