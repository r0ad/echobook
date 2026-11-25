package io.r0ad.echobook.application.render;

import io.r0ad.echobook.common.BusinessException;
import io.r0ad.echobook.common.ErrorCode;
import io.r0ad.echobook.domain.book.Book;
import io.r0ad.echobook.domain.book.BookRepository;
import io.r0ad.echobook.domain.outline.Outline;
import io.r0ad.echobook.domain.outline.OutlineNode;
import io.r0ad.echobook.domain.outline.OutlineRepository;
import io.r0ad.echobook.domain.story.Story;
import io.r0ad.echobook.domain.story.StoryRepository;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

/** 生成预览：读最新目录与讲述，装配渲染输入，交给 PreviewRenderer。只读。 */
public class PreviewService {

  private final BookRepository books;
  private final StoryRepository stories;
  private final OutlineRepository outlines;
  private final PreviewRenderer renderer;

  public PreviewService(
      BookRepository books,
      StoryRepository stories,
      OutlineRepository outlines,
      PreviewRenderer renderer) {
    this.books = books;
    this.stories = stories;
    this.outlines = outlines;
    this.renderer = renderer;
  }

  public PreviewResult render(String userId, String bookId) {
    if (!books.isMember(bookId, userId)) {
      throw new BusinessException(ErrorCode.NOT_FOUND, "书不存在");
    }
    Book book = books.findById(bookId)
        .orElseThrow(() -> new BusinessException(ErrorCode.NOT_FOUND, "书不存在"));
    Outline outline = outlines.findLatest(bookId)
        .orElseThrow(() -> new BusinessException(
            ErrorCode.PREVIEW_REQUIRES_OUTLINE, "先生成目录，再预览"));

    Map<String, Story> byId = new LinkedHashMap<>();
    for (Story story : stories.findByBookId(bookId)) {
      byId.put(story.id(), story);
    }

    List<PreviewChapter> chapters = outline.chapters().stream()
        .map(chapter -> toPreviewChapter(outline, chapter, byId))
        .filter(chapter -> !chapter.stories().isEmpty())
        .toList();

    return renderer.render(new PreviewBook(
        book.title(), book.subtitle(), book.dedication(), chapters));
  }

  private PreviewChapter toPreviewChapter(
      Outline outline, OutlineNode chapter, Map<String, Story> byId) {
    List<PreviewStory> chapterStories = outline.storiesOf(chapter.id()).stream()
        .map(node -> byId.get(node.storyId()))
        .filter(Objects::nonNull)
        .map(story -> new PreviewStory(storyTitle(story.content()), story.content(), 0))
        .toList();
    return new PreviewChapter(chapter.theme().label(), chapter.title(), chapterStories);
  }

  /** 取第一句前 24 字作篇标题；第一句过长时截断，避免版面出现整段正文。 */
  static String storyTitle(String content) {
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
