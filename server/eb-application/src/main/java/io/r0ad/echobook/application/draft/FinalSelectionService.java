package io.r0ad.echobook.application.draft;

import io.r0ad.echobook.common.BusinessException;
import io.r0ad.echobook.common.ErrorCode;
import io.r0ad.echobook.domain.book.BookRepository;
import io.r0ad.echobook.domain.draft.Draft;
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

  public FinalStatus confirm(
      String userId, String bookId, String storyId, FinalSource source, String draftId) {
    requireMember(bookId, userId);
    Story story =
        stories
            .findById(storyId)
            .orElseThrow(() -> new BusinessException(ErrorCode.NOT_FOUND, "讲述不存在"));
    if (!story.bookId().equals(bookId)) {
      throw new BusinessException(ErrorCode.NOT_FOUND, "讲述不存在");
    }
    if (source == null) {
      throw new BusinessException(ErrorCode.VALIDATION_FAILED, "确认方式不能为空");
    }

    String selectedDraftId = draftId == null ? null : draftId.strip();
    if (source == FinalSource.ORIGINAL) {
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
    }

    while (true) {
      StoryConfirmation latest = confirmations.findLatestByStory(storyId).orElse(null);
      if (latest != null
          && latest.source() == source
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
              source,
              selectedDraftId,
              userId,
              now);
      if (confirmations.appendIfAbsent(candidate)) {
        return statusFor(story, candidate);
      }
    }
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
}
