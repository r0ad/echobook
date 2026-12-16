package io.r0ad.echobook.application.draft;

import io.r0ad.echobook.common.BusinessException;
import io.r0ad.echobook.common.ErrorCode;
import io.r0ad.echobook.domain.book.Book;
import io.r0ad.echobook.domain.book.BookRepository;
import io.r0ad.echobook.domain.draft.Draft;
import io.r0ad.echobook.domain.draft.DraftFact;
import io.r0ad.echobook.domain.draft.DraftGenerator;
import io.r0ad.echobook.domain.draft.DraftParagraph;
import io.r0ad.echobook.domain.draft.DraftRepository;
import io.r0ad.echobook.domain.draft.DraftStatus;
import io.r0ad.echobook.domain.draft.DraftWithParagraphs;
import io.r0ad.echobook.domain.draft.ExtractedFact;
import io.r0ad.echobook.domain.draft.FactChecker;
import io.r0ad.echobook.domain.draft.FactResolution;
import io.r0ad.echobook.domain.draft.FactStatus;
import io.r0ad.echobook.domain.draft.FactType;
import io.r0ad.echobook.domain.draft.GenerateDraftInput;
import io.r0ad.echobook.domain.draft.GeneratedDraft;
import io.r0ad.echobook.domain.draft.GeneratedParagraph;
import io.r0ad.echobook.domain.draft.VerificationStatus;
import io.r0ad.echobook.domain.story.Story;
import io.r0ad.echobook.domain.story.StoryRepository;
import java.time.Clock;
import java.time.Instant;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;

public class DraftService {

  public enum FactAction {
    CONFIRM,
    CORRECT,
    REMOVE
  }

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
          newCheckedParagraph(
              UUID.randomUUID().toString(),
              draftId,
              orderNo++,
              paragraph.text(),
              paragraph.sourceQuote(),
              paragraph.needsConfirmation(),
              now,
              story.content()));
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
      String newParagraphId = UUID.randomUUID().toString();
      if (paragraph.source() != null) {
        DraftParagraph source = paragraph.source();
        List<DraftFact> copied = copyFacts(source.facts(), revisedDraftId, newParagraphId);
        VerificationStatus status = statusFor(copied, source.verificationStatus());
        revisedParagraphs.add(
            DraftParagraph.of(
                newParagraphId,
                revisedDraftId,
                orderNo++,
                paragraph.text(),
                paragraph.sourceQuote(),
                paragraph.needsConfirmation(),
                now,
                status,
                copied));
      } else {
        revisedParagraphs.add(
            newCheckedParagraph(
                newParagraphId,
                revisedDraftId,
                orderNo++,
                paragraph.text(),
                paragraph.sourceQuote(),
                paragraph.needsConfirmation(),
                now,
                story.content()));
      }
    }
    if (!drafts.trySave(revised, revisedParagraphs)) {
      throw new BusinessException(
          ErrorCode.DRAFT_VERSION_CONFLICT, "成稿已有更新版本，请重新载入");
    }
    return new DraftWithParagraphs(revised, revisedParagraphs);
  }

  /**
   * 逐条处置事实。confirm 只把该事实标记为作者已核对并追加新版本；correct/remove
   * 复用修订校验链路生成新版本，新正文或新段落仍需逐条核对。
   */
  public DraftWithParagraphs resolveFact(
      String userId,
      String draftId,
      String factId,
      String action,
      String correctedText,
      Integer baseVersion) {
    DraftWithParagraphs base =
        drafts.findById(draftId)
            .orElseThrow(() -> new BusinessException(ErrorCode.NOT_FOUND, "成稿不存在"));
    Draft draft = base.draft();
    requireMember(draft.bookId(), userId);
    if (baseVersion == null) {
      throw new BusinessException(ErrorCode.VALIDATION_FAILED, "基准版本不能为空");
    }
    if (baseVersion != draft.version()) {
      throw new BusinessException(
          ErrorCode.DRAFT_VERSION_CONFLICT, "成稿已有更新版本，请重新载入");
    }
    FactAction parsed = parseAction(action);
    String normalizedFactId = factId == null ? "" : factId.strip();
    if (normalizedFactId.isEmpty()) {
      throw new BusinessException(ErrorCode.VALIDATION_FAILED, "事实标识不能为空");
    }
    DraftFact target = null;
    DraftParagraph targetParagraph = null;
    for (DraftParagraph paragraph : base.paragraphs()) {
      for (DraftFact fact : paragraph.facts()) {
        if (fact.id().equals(normalizedFactId)) {
          target = fact;
          targetParagraph = paragraph;
        }
      }
    }
    if (target == null || targetParagraph == null) {
      throw new BusinessException(ErrorCode.NOT_FOUND, "事实不存在");
    }
    if (target.resolution() != FactResolution.PENDING) {
      throw new BusinessException(ErrorCode.VALIDATION_FAILED, "该事实已处理，请刷新成稿");
    }
    if (parsed == FactAction.CONFIRM) {
      return confirmFact(userId, base, target, baseVersion);
    }
    List<ParagraphRevision> revisions = new ArrayList<>();
    for (DraftParagraph paragraph : base.paragraphs()) {
      if (parsed == FactAction.REMOVE && paragraph.id().equals(targetParagraph.id())) {
        continue;
      }
      if (parsed == FactAction.CORRECT && paragraph.id().equals(targetParagraph.id())) {
        revisions.add(new ParagraphRevision(correctedText, paragraph.sourceQuote()));
      } else {
        revisions.add(new ParagraphRevision(paragraph.text(), paragraph.sourceQuote()));
      }
    }
    if (parsed == FactAction.CORRECT && (correctedText == null || correctedText.isBlank())) {
      throw new BusinessException(ErrorCode.VALIDATION_FAILED, "更正后的正文不能为空");
    }
    return revise(userId, draft.bookId(), draftId, baseVersion, draft.title(), revisions);
  }

  private DraftWithParagraphs confirmFact(
      String userId,
      DraftWithParagraphs base,
      DraftFact target,
      Integer baseVersion) {
    Draft draft = base.draft();
    if (baseVersion != draft.version()) {
      throw new BusinessException(
          ErrorCode.DRAFT_VERSION_CONFLICT, "成稿已有更新版本，请重新载入");
    }
    Instant now = clock.instant();
    String newDraftId = UUID.randomUUID().toString();
    Draft revised =
        new Draft(
            newDraftId,
            draft.bookId(),
            draft.storyId(),
            draft.version() + 1,
            draft.title(),
            DraftStatus.DRAFT,
            "manual",
            now);
    List<DraftParagraph> newParagraphs = new ArrayList<>();
    int orderNo = 1;
    for (DraftParagraph paragraph : base.paragraphs()) {
      String newParagraphId = UUID.randomUUID().toString();
      List<DraftFact> copied = new ArrayList<>();
      int factOrder = 1;
      for (DraftFact fact : paragraph.facts()) {
        String newFactId = UUID.randomUUID().toString();
        if (fact.id().equals(target.id())) {
          copied.add(
              fact.confirmedBy(newFactId, newDraftId, newParagraphId, factOrder++, userId, now));
        } else {
          copied.add(fact.copyTo(newFactId, newDraftId, newParagraphId, factOrder++));
        }
      }
      VerificationStatus status = statusFor(copied, paragraph.verificationStatus());
      newParagraphs.add(
          DraftParagraph.of(
              newParagraphId,
              newDraftId,
              orderNo++,
              paragraph.text(),
              paragraph.sourceQuote(),
              paragraph.needsConfirmation(),
              now,
              status,
              copied));
    }
    if (!drafts.trySave(revised, newParagraphs)) {
      throw new BusinessException(
          ErrorCode.DRAFT_VERSION_CONFLICT, "成稿已有更新版本，请重新载入");
    }
    return new DraftWithParagraphs(revised, newParagraphs);
  }

  private static FactAction parseAction(String action) {
    if (action == null || action.isBlank()) {
      throw new BusinessException(ErrorCode.VALIDATION_FAILED, "处置动作不能为空");
    }
    try {
      return FactAction.valueOf(action.strip().toUpperCase(Locale.ROOT));
    } catch (IllegalArgumentException error) {
      throw new BusinessException(ErrorCode.VALIDATION_FAILED, "处置动作不合法");
    }
  }

  private static DraftParagraph newCheckedParagraph(
      String paragraphId,
      String draftId,
      int orderNo,
      String rawText,
      String sourceQuote,
      boolean needsConfirmation,
      Instant now,
      String storyContent) {
    String normalized = DraftParagraph.normalizeForConfirmation(rawText, needsConfirmation);
    List<ExtractedFact> extracted = new ArrayList<>(FactChecker.check(normalized, storyContent));
    if (extracted.isEmpty() && needsConfirmation) {
      boolean verbatim = FactChecker.isVerbatim(normalized, storyContent);
      String clean = stripMark(normalized);
      extracted.add(
          new ExtractedFact(
              FactType.STATEMENT,
              clean.length() <= 80 ? clean : clean.substring(0, 80),
              verbatim ? FactStatus.SUPPORTED : FactStatus.UNSUPPORTED,
              verbatim ? "原文中逐字出现，仍需作者确认是否入稿" : "讲述原文中未找到整段对应表述"));
    }
    List<DraftFact> facts = new ArrayList<>();
    int factOrder = 1;
    for (ExtractedFact fact : extracted) {
      facts.add(
          new DraftFact(
              UUID.randomUUID().toString(),
              draftId,
              paragraphId,
              factOrder++,
              fact.type(),
              fact.value(),
              fact.status(),
              fact.evidence(),
              FactResolution.PENDING,
              null,
              null));
    }
    VerificationStatus status =
        facts.isEmpty() ? VerificationStatus.VERIFIED : VerificationStatus.UNVERIFIED;
    return DraftParagraph.of(
        paragraphId, draftId, orderNo, normalized, sourceQuote, needsConfirmation, now, status, facts);
  }

  private static List<DraftFact> copyFacts(
      List<DraftFact> oldFacts, String newDraftId, String newParagraphId) {
    List<DraftFact> copied = new ArrayList<>();
    int order = 1;
    for (DraftFact fact : oldFacts) {
      copied.add(fact.copyTo(UUID.randomUUID().toString(), newDraftId, newParagraphId, order++));
    }
    return copied;
  }

  private static VerificationStatus statusFor(
      List<DraftFact> facts, VerificationStatus oldStatus) {
    boolean hasPending =
        facts.stream().anyMatch(fact -> fact.resolution() == FactResolution.PENDING);
    return hasPending ? VerificationStatus.UNVERIFIED : VerificationStatus.VERIFIED;
  }

  private static String stripMark(String text) {
    String cleaned = text.strip();
    while (cleaned.endsWith(DraftParagraph.CONFIRMATION_MARK)) {
      cleaned =
          cleaned.substring(0, cleaned.length() - DraftParagraph.CONFIRMATION_MARK.length())
              .stripTrailing();
    }
    return cleaned.strip();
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

    Map<ParagraphKey, Deque<DraftParagraph>> inheritedParagraphs = new HashMap<>();
    for (DraftParagraph paragraph : baseParagraphs) {
      ParagraphKey key =
          new ParagraphKey(paragraph.text().strip(), paragraph.sourceQuote().strip());
      inheritedParagraphs.computeIfAbsent(key, ignored -> new ArrayDeque<>()).addLast(paragraph);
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

      Deque<DraftParagraph> candidates =
          inheritedParagraphs.get(new ParagraphKey(rawText, quote));
      DraftParagraph source =
          candidates == null || candidates.isEmpty() ? null : candidates.pollFirst();
      boolean needsConfirmation = source == null || source.needsConfirmation();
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
      validated.add(
          new ValidatedParagraph(normalizedText, quote, needsConfirmation, source));
    }
    return validated;
  }

  private static BusinessException invalidParagraph(int number, String reason) {
    return new BusinessException(ErrorCode.VALIDATION_FAILED, "第 " + number + " 段" + reason);
  }

  private record ParagraphKey(String text, String sourceQuote) {}

  private record ValidatedParagraph(
      String text, String sourceQuote, boolean needsConfirmation, DraftParagraph source) {}

  private void requireMember(String bookId, String userId) {
    if (!books.isMember(bookId, userId)) {
      // 非成员与不存在同一错误，避免泄露资源是否存在
      throw new BusinessException(ErrorCode.NOT_FOUND, "书不存在");
    }
  }
}
