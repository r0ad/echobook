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
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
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
    io.r0ad.echobook.application.book.BookAccess.requireWriter(books, story.bookId(), userId);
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

  public DraftWithParagraphs revise(
      String userId,
      String bookId,
      String draftId,
      Integer baseVersion,
      String title,
      List<ParagraphRevision> paragraphs) {
    DraftWithParagraphs base =
        drafts.findById(draftId)
            .orElseThrow(() -> new BusinessException(ErrorCode.NOT_FOUND, "成稿不存在"));
    Draft draft = base.draft();
    io.r0ad.echobook.application.book.BookAccess.requireWriter(books, bookId, userId);
    if (!draft.bookId().equals(bookId)) {
      throw new BusinessException(ErrorCode.NOT_FOUND, "成稿不存在");
    }
    Story story =
        stories
            .findById(draft.storyId())
            .orElseThrow(() -> new BusinessException(ErrorCode.NOT_FOUND, "讲述不存在"));
    if (!story.bookId().equals(bookId) || !story.id().equals(draft.storyId())) {
      throw new BusinessException(ErrorCode.NOT_FOUND, "讲述不存在");
    }
    if (baseVersion == null) {
      throw new BusinessException(ErrorCode.VALIDATION_FAILED, "基准版本不能为空");
    }
    if (baseVersion != draft.version()) {
      throw new BusinessException(
          ErrorCode.DRAFT_VERSION_CONFLICT, "成稿已有更新版本，请重新载入");
    }
    String normalizedTitle = validateTitle(title);
    List<ValidatedParagraph> validated =
        validateParagraphs(story, base.paragraphs(), paragraphs);
    Instant now = clock.instant();
    String revisedDraftId = UUID.randomUUID().toString();
    Draft revised =
        new Draft(
            revisedDraftId,
            draft.bookId(),
            draft.storyId(),
            draft.version() + 1,
            normalizedTitle,
            DraftStatus.DRAFT,
            "manual",
            now);
    List<DraftParagraph> revisedParagraphs = new ArrayList<>();
    int orderNo = 1;
    for (ValidatedParagraph paragraph : validated) {
      revisedParagraphs.add(
          DraftParagraph.of(
              UUID.randomUUID().toString(),
              revisedDraftId,
              orderNo++,
              paragraph.text(),
              paragraph.sourceQuote(),
              paragraph.needsConfirmation(),
              now));
    }
    if (!drafts.trySave(revised, revisedParagraphs)) {
      throw new BusinessException(
          ErrorCode.DRAFT_VERSION_CONFLICT, "成稿已有更新版本，请重新载入");
    }
    return new DraftWithParagraphs(revised, revisedParagraphs);
  }

  private static String validateTitle(String title) {
    String normalized = title == null ? "" : title.strip();
    if (normalized.isEmpty()) {
      throw new BusinessException(ErrorCode.VALIDATION_FAILED, "标题不能为空");
    }
    if (normalized.length() > Draft.MAX_TITLE_LENGTH) {
      throw new BusinessException(
          ErrorCode.VALIDATION_FAILED, "标题最多 " + Draft.MAX_TITLE_LENGTH + " 个字");
    }
    return normalized;
  }

  private static List<ValidatedParagraph> validateParagraphs(
      Story story, List<DraftParagraph> baseParagraphs, List<ParagraphRevision> submitted) {
    if (submitted == null || submitted.isEmpty()) {
      throw new BusinessException(ErrorCode.VALIDATION_FAILED, "至少保留一个段落");
    }

    Map<ParagraphKey, Deque<Boolean>> inheritedFlags = new HashMap<>();
    for (DraftParagraph paragraph : baseParagraphs) {
      ParagraphKey key =
          new ParagraphKey(paragraph.text().strip(), paragraph.sourceQuote().strip());
      inheritedFlags.computeIfAbsent(key, ignored -> new ArrayDeque<>())
          .addLast(paragraph.needsConfirmation());
    }

    List<ValidatedParagraph> validated = new ArrayList<>();
    for (int index = 0; index < submitted.size(); index++) {
      int number = index + 1;
      ParagraphRevision paragraph = submitted.get(index);
      if (paragraph == null) {
        throw invalidParagraph(number, "不能为空");
      }
      String rawText = paragraph.text() == null ? "" : paragraph.text().strip();
      if (rawText.isEmpty()) {
        throw invalidParagraph(number, "正文不能为空");
      }
      String quote = paragraph.sourceQuote() == null ? "" : paragraph.sourceQuote().strip();
      if (quote.isEmpty()) {
        throw invalidParagraph(number, "必须带原文出处");
      }
      if (quote.length() > DraftParagraph.MAX_QUOTE_LENGTH) {
        throw invalidParagraph(
            number, "出处最多 " + DraftParagraph.MAX_QUOTE_LENGTH + " 个字");
      }
      if (!story.content().contains(quote)) {
        throw invalidParagraph(number, "出处必须逐字来自讲述原文");
      }

      Deque<Boolean> flags = inheritedFlags.get(new ParagraphKey(rawText, quote));
      boolean needsConfirmation = flags == null || flags.isEmpty() ? true : flags.pollFirst();
      String normalizedText;
      try {
        normalizedText =
            DraftParagraph.normalizeForConfirmation(rawText, needsConfirmation);
      } catch (IllegalArgumentException exception) {
        throw invalidParagraph(number, exception.getMessage());
      }
      if (normalizedText.length() > DraftParagraph.MAX_TEXT_LENGTH) {
        throw invalidParagraph(
            number, "正文最多 " + DraftParagraph.MAX_TEXT_LENGTH + " 个字");
      }
      validated.add(new ValidatedParagraph(normalizedText, quote, needsConfirmation));
    }
    return validated;
  }

  private static BusinessException invalidParagraph(int number, String reason) {
    return new BusinessException(ErrorCode.VALIDATION_FAILED, "第 " + number + " 段" + reason);
  }

  private record ParagraphKey(String text, String sourceQuote) {}

  private record ValidatedParagraph(
      String text, String sourceQuote, boolean needsConfirmation) {}

  private void requireMember(String bookId, String userId) {
    if (!books.isMember(bookId, userId)) {
      // 非成员与不存在同一错误，避免泄露资源是否存在
      throw new BusinessException(ErrorCode.NOT_FOUND, "书不存在");
    }
  }
}
