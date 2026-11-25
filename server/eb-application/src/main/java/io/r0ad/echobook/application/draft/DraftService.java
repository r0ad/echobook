package io.r0ad.echobook.application.draft;

import io.r0ad.echobook.common.BusinessException;
import io.r0ad.echobook.common.ErrorCode;
import io.r0ad.echobook.domain.book.Book;
import io.r0ad.echobook.domain.book.BookRepository;
import io.r0ad.echobook.domain.draft.Draft;
import io.r0ad.echobook.domain.draft.DraftGenerator;
import io.r0ad.echobook.domain.draft.DraftParagraph;
import io.r0ad.echobook.domain.draft.DraftRepository;
import io.r0ad.echobook.domain.draft.DraftStatus;
import io.r0ad.echobook.domain.draft.DraftWithParagraphs;
import io.r0ad.echobook.domain.draft.GenerateDraftInput;
import io.r0ad.echobook.domain.draft.GeneratedDraft;
import io.r0ad.echobook.domain.draft.GeneratedParagraph;
import io.r0ad.echobook.domain.story.Story;
import io.r0ad.echobook.domain.story.StoryRepository;
import java.time.Clock;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

public class DraftService {

  private final BookRepository books;
  private final StoryRepository stories;
  private final DraftRepository drafts;
  private final DraftGenerator generator;
  private final Clock clock;

  public DraftService(
      BookRepository books,
      StoryRepository stories,
      DraftRepository drafts,
      DraftGenerator generator,
      Clock clock) {
    this.books = books;
    this.stories = stories;
    this.drafts = drafts;
    this.generator = generator;
    this.clock = clock;
  }

  public DraftWithParagraphs generate(String userId, String storyId) {
    Story story = stories.findById(storyId)
        .orElseThrow(() -> new BusinessException(ErrorCode.NOT_FOUND, "讲述不存在"));
    requireMember(story.bookId(), userId);
    Book book = books.findById(story.bookId())
        .orElseThrow(() -> new BusinessException(ErrorCode.NOT_FOUND, "书不存在"));

    GeneratedDraft generated =
        generator.generate(new GenerateDraftInput(book.title(), story.content()));
    Instant now = clock.instant();
    String draftId = UUID.randomUUID().toString();
    List<DraftParagraph> paragraphs = new ArrayList<>();
    int orderNo = 1;
    for (GeneratedParagraph paragraph : generated.paragraphs()) {
      if (!story.content().contains(paragraph.sourceQuote())) {
        continue;
      }
      paragraphs.add(
          DraftParagraph.of(
              UUID.randomUUID().toString(),
              draftId,
              orderNo++,
              paragraph.text(),
              paragraph.sourceQuote(),
              paragraph.needsConfirmation(),
              now));
    }
    if (paragraphs.isEmpty()) {
      throw new BusinessException(
          ErrorCode.SERVICE_UNAVAILABLE, "成稿生成失败：没有可回溯原话的段落");
    }

    String title = generated.title();
    if (title.length() > Draft.MAX_TITLE_LENGTH) {
      title = title.substring(0, Draft.MAX_TITLE_LENGTH);
    }
    int version = drafts.nextVersion(storyId);
    Draft draft =
        new Draft(draftId, story.bookId(), storyId, version, title, DraftStatus.DRAFT, "stub", now);
    drafts.save(draft, paragraphs);
    return new DraftWithParagraphs(draft, paragraphs);
  }

  public DraftWithParagraphs get(String userId, String draftId) {
    DraftWithParagraphs found = drafts.findById(draftId)
        .orElseThrow(() -> new BusinessException(ErrorCode.NOT_FOUND, "成稿不存在"));
    requireMember(found.draft().bookId(), userId);
    return found;
  }

  public List<Draft> listVersions(String userId, String storyId) {
    Story story = stories.findById(storyId)
        .orElseThrow(() -> new BusinessException(ErrorCode.NOT_FOUND, "讲述不存在"));
    requireMember(story.bookId(), userId);
    return drafts.listByStory(storyId);
  }

  private void requireMember(String bookId, String userId) {
    if (!books.isMember(bookId, userId)) {
      // 非成员与不存在同一错误，避免泄露资源是否存在
      throw new BusinessException(ErrorCode.NOT_FOUND, "书不存在");
    }
  }
}
