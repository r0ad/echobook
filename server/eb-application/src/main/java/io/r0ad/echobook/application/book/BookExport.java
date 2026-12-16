package io.r0ad.echobook.application.book;

import io.r0ad.echobook.domain.book.Book;
import io.r0ad.echobook.domain.draft.DraftWithParagraphs;
import io.r0ad.echobook.domain.memory.Memory;
import io.r0ad.echobook.domain.outline.Outline;
import io.r0ad.echobook.domain.story.Story;
import java.time.Instant;
import java.util.List;
import java.util.Map;

/** 可携带的书籍档案：正文、记忆、大纲与各段成稿的完整 JSON 结构。 */
public record BookExport(
    int formatVersion,
    Instant exportedAt,
    Book book,
    List<Story> stories,
    List<Memory> memories,
    Outline latestOutline,
    Map<String, List<DraftWithParagraphs>> draftsByStory) {

  public BookExport {
    stories = List.copyOf(stories);
    memories = List.copyOf(memories);
    draftsByStory = Map.copyOf(draftsByStory);
  }
}
