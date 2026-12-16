package io.r0ad.echobook.application.draft;

import io.r0ad.echobook.common.BusinessException;
import io.r0ad.echobook.common.ErrorCode;
import io.r0ad.echobook.domain.book.BookRepository;
import io.r0ad.echobook.domain.draft.Draft;
import io.r0ad.echobook.domain.draft.DraftParagraph;
import io.r0ad.echobook.domain.draft.DraftRepository;
import io.r0ad.echobook.domain.draft.DraftWithParagraphs;
import io.r0ad.echobook.domain.draft.FinalSource;
import io.r0ad.echobook.domain.draft.FinalStatus;
import io.r0ad.echobook.domain.draft.StoryConfirmation;
import io.r0ad.echobook.domain.draft.StoryConfirmationRepository;
import io.r0ad.echobook.domain.story.Story;
import io.r0ad.echobook.domain.story.StoryRepository;
import java.time.Clock;
import java.time.Instant;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;

/** Selects and records the effective final copy for each story. */
public class FinalSelectionService {

  private final BookRepository books;
  private final StoryRepository stories;
  private final DraftRepository drafts;
  private final StoryConfirmationRepository confirmations;
  private final Clock clock;

  public FinalSelectionService(
      BookRepository books,
      StoryRepository stories,
      DraftRepository drafts,
      StoryConfirmationRepository confirmations,
      Clock clock) {
    this.books = books;
    this.stories = stories;
    this.drafts = drafts;
    this.confirmations = confirmations;
    this.clock = clock;
  }

  /**
   * 确认一篇讲述的生效最终稿。权限校验先于 source / draftId 的语法校验，
   * 这样非成员即使提交畸形请求也只能得到 404，不能探测到校验差异。
   */
  public FinalStatus confirm(
      String userId, String bookId, String storyId, String source, String draftId) {
    io.r0ad.echobook.application.book.BookAccess.requireWriter(books, bookId, userId);
    Story story =
        stories
            .findById(storyId)
            .orElseThrow(() -> new BusinessException(ErrorCode.NOT_FOUND, "讲述不存在"));
    if (!story.bookId().equals(bookId)) {
      throw new BusinessException(ErrorCode.NOT_FOUND, "讲述不存在");
    }
    FinalSource parsedSource = parseSource(source);

    String selectedDraftId = draftId == null ? null : draftId.strip();
    if (parsedSource == FinalSource.ORIGINAL) {
      if (selectedDraftId != null && !selectedDraftId.isEmpty()) {
        throw new BusinessException(
            ErrorCode.VALIDATION_FAILED, "使用讲述原话时不能指定成稿");
      }
      selectedDraftId = null;
    } else {
      if (selectedDraftId == null || selectedDraftId.isEmpty()) {
        throw new BusinessException(ErrorCode.VALIDATION_FAILED, "请选择要确认的成稿");
      }
      DraftWithParagraphs selected =
          drafts
              .findById(selectedDraftId)
              .orElseThrow(() -> new BusinessException(ErrorCode.NOT_FOUND, "成稿不存在"));
      if (!selected.draft().bookId().equals(bookId)
          || !selected.draft().storyId().equals(storyId)
          || selected.paragraphs().isEmpty()) {
        throw new BusinessException(ErrorCode.NOT_FOUND, "成稿不存在");
      }
      if (selected.pendingFacts() > 0) {
        throw new BusinessException(
            ErrorCode.FACT_UNVERIFIED_PENDING,
            "这一版还有 " + selected.pendingFacts() + " 条未核对事实，请逐条确认、更正或删去对应段落后再确认入书");
      }
    }

    while (true) {
      StoryConfirmation latest = confirmations.findLatestByStory(storyId).orElse(null);
      if (latest != null
          && latest.source() == parsedSource
          && Objects.equals(latest.draftId(), selectedDraftId)) {
        return statusFor(story, latest);
      }
      int revision = 1 + (latest == null ? 0 : latest.revision());
      Instant now = clock.instant();
      StoryConfirmation candidate =
          new StoryConfirmation(
              UUID.randomUUID().toString(),
              bookId,
              storyId,
              revision,
              parsedSource,
              selectedDraftId,
              userId,
              now);
      if (confirmations.appendIfAbsent(candidate)) {
        return statusFor(story, candidate);
      }
    }
  }

  private static FinalSource parseSource(String source) {
    if (source == null || source.isBlank()) {
      throw new BusinessException(ErrorCode.VALIDATION_FAILED, "确认方式不能为空");
    }
    try {
      return FinalSource.valueOf(source);
    } catch (IllegalArgumentException error) {
      throw new BusinessException(ErrorCode.VALIDATION_FAILED, "确认方式不合法");
    }
  }

  /** 按讲述列表顺序返回每篇当前的最终稿状态；未确认与坏引用都不写确认记录。 */
  public List<FinalStatus> list(String userId, String bookId) {
    requireMember(bookId, userId);
    Map<String, StoryConfirmation> latestByStory = new LinkedHashMap<>();
    for (StoryConfirmation confirmation : confirmations.findLatestByBookId(bookId)) {
      latestByStory.put(confirmation.storyId(), confirmation);
    }
    return stories.findByBookId(bookId).stream()
        .map(
            story -> {
              StoryConfirmation latest = latestByStory.get(story.id());
              return latest == null ? FinalStatus.unconfirmed(story.id()) : statusFor(story, latest);
            })
        .toList();
  }

  /**
   * 将一篇讲述解析成可用于预览的标题与段落。只读，不修改确认记录或草稿。
   *
   * @throws BusinessException 当已确认的草稿缺失、归属不符或没有段落（EB-40903）
   */
  public ResolvedFinal resolveForPreview(Story story) {
    Objects.requireNonNull(story, "story");
    StoryConfirmation latest = confirmations.findLatestByStory(story.id()).orElse(null);
    if (latest == null) {
      return new ResolvedFinal(
          storyTitle(story.content()), List.of(story.content()), false, null, null, null, 0);
    }
    if (latest.source() == FinalSource.ORIGINAL) {
      return new ResolvedFinal(
          storyTitle(story.content()),
          List.of(story.content()),
          true,
          FinalSource.ORIGINAL,
          null,
          null,
          latest.revision());
    }
    DraftWithParagraphs selected =
        drafts
            .findById(latest.draftId())
            .orElseThrow(FinalSelectionService::draftUnavailable);
    Draft draft = selected.draft();
    if (!draft.bookId().equals(story.bookId())
        || !draft.storyId().equals(story.id())
        || selected.paragraphs().isEmpty()) {
      throw draftUnavailable();
    }
    if (selected.pendingFacts() > 0) {
      throw new BusinessException(
          ErrorCode.FACT_UNVERIFIED_PENDING,
          "已确认的成稿还有 " + selected.pendingFacts() + " 条未核对事实，请核对后重新确认最终稿");
    }
    List<String> paragraphs =
        selected.paragraphs().stream()
            .sorted(Comparator.comparingInt(DraftParagraph::orderNo))
            .map(DraftParagraph::text)
            .toList();
    return new ResolvedFinal(
        draft.title(),
        paragraphs,
        true,
        FinalSource.DRAFT,
        latest.draftId(),
        draft.version(),
        latest.revision());
  }

  private FinalStatus statusFor(Story story, StoryConfirmation latest) {
    if (latest.source() == FinalSource.ORIGINAL) {
      return new FinalStatus(
          story.id(),
          true,
          FinalSource.ORIGINAL,
          null,
          null,
          latest.revision(),
          latest.confirmedBy(),
          latest.confirmedAt());
    }
    Optional<DraftWithParagraphs> selected = drafts.findById(latest.draftId());
    if (selected.isEmpty()) {
      return FinalStatus.unavailableDraft(story.id(), latest.draftId(), latest);
    }
    DraftWithParagraphs draftWithParagraphs = selected.get();
    Draft draft = draftWithParagraphs.draft();
    if (!draft.bookId().equals(story.bookId())
        || !draft.storyId().equals(story.id())
        || draftWithParagraphs.paragraphs().isEmpty()) {
      return FinalStatus.unavailableDraft(story.id(), latest.draftId(), latest);
    }
    return new FinalStatus(
        story.id(),
        true,
        FinalSource.DRAFT,
        latest.draftId(),
        draft.version(),
        latest.revision(),
        latest.confirmedBy(),
        latest.confirmedAt());
  }

  private void requireMember(String bookId, String userId) {
    if (!books.isMember(bookId, userId)) {
      // 非成员与不存在同一错误，避免泄露资源是否存在
      throw new BusinessException(ErrorCode.NOT_FOUND, "书不存在");
    }
  }

  private static BusinessException draftUnavailable() {
    return new BusinessException(
        ErrorCode.FINAL_DRAFT_UNAVAILABLE, "已确认的成稿暂不可用，请重新确认");
  }

  /** 与预览既有口径一致：取第一句前 24 字作篇标题，空标题回退「一段往事」。 */
  private static String storyTitle(String content) {
    String first = content == null ? "" : content.strip();
    int cut = first.length();
    for (int i = 0; i < first.length(); i++) {
      char c = first.charAt(i);
      if (c == '。' || c == '！' || c == '？' || c == '!' || c == '?' || c == '；'
          || c == ';' || c == '\n') {
        cut = i;
        break;
      }
    }
    String title = first.substring(0, cut).strip();
    if (title.length() > 24) {
      title = title.substring(0, 24);
    }
    return title.isBlank() ? "一段往事" : title;
  }
}
