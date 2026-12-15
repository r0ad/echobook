package io.r0ad.echobook.application.render;

import io.r0ad.echobook.application.draft.FinalSelectionService;
import io.r0ad.echobook.application.draft.ResolvedFinal;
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
  private final FinalSelectionService finals;
  private final PreviewRenderer renderer;

  public PreviewService(
      BookRepository books,
      StoryRepository stories,
      OutlineRepository outlines,
      FinalSelectionService finals,
      PreviewRenderer renderer) {
    this.books = books;
    this.stories = stories;
    this.outlines = outlines;
    this.finals = finals;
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

    // 预览必须先把整本书里每篇讲述的生效最终稿都解析完：
    // 列表页和告警按全书统计，任何一篇（即使暂未入目录）的坏引用都应阻止渲染。
    Map<String, PreviewStory> previewById = new LinkedHashMap<>();
    for (Story story : stories.findByBookId(bookId)) {
      ResolvedFinal resolved = finals.resolveForPreview(story);
      previewById.put(story.id(), new PreviewStory(resolved.title(), resolved.paragraphs(), 0));
    }

    List<PreviewChapter> chapters = outline.chapters().stream()
        .map(chapter -> toPreviewChapter(outline, chapter, previewById))
        .filter(chapter -> !chapter.stories().isEmpty())
        .toList();

    return renderer.render(new PreviewBook(
        book.title(), book.subtitle(), book.dedication(), chapters));
  }

  private PreviewChapter toPreviewChapter(
      Outline outline, OutlineNode chapter, Map<String, PreviewStory> previewById) {
    List<PreviewStory> chapterStories = outline.storiesOf(chapter.id()).stream()
        .map(node -> previewById.get(node.storyId()))
        .filter(Objects::nonNull)
        .toList();
    return new PreviewChapter(chapter.theme().label(), chapter.title(), chapterStories);
  }
}
