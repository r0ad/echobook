package io.r0ad.echobook.application.conversation;

import io.r0ad.echobook.domain.memory.Memory;
import io.r0ad.echobook.domain.memory.MemoryRepository;
import io.r0ad.echobook.domain.memory.MemoryStatus;
import io.r0ad.echobook.domain.memory.MemoryType;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/** 从当前书已确认的记忆中确定性挑选会话上下文；只读，不修改任何记忆状态。 */
public class BookContextAssembler {

  public static final int DEFAULT_LIMIT = 20;

  private final MemoryRepository memories;
  private final int limit;

  public BookContextAssembler(MemoryRepository memories) {
    this(memories, DEFAULT_LIMIT);
  }

  public BookContextAssembler(MemoryRepository memories, int limit) {
    this.memories = memories;
    this.limit = Math.max(1, limit);
  }

  /**
   * 只返回当前书的 confirmed 记忆。相关度是输入与记忆 value+quote 的字符二元组交集数，
   * 然后按更新时间倒序、id 升序兜底；最多 limit 条。
   */
  public List<Memory> assemble(String bookId, String userMessage) {
    Set<String> query = bigrams(userMessage);
    List<Memory> confirmed =
        memories.listByBook(bookId, List.of(MemoryStatus.CONFIRMED)).stream()
            .filter(memory -> bookId.equals(memory.bookId()))
            .filter(memory -> memory.status() == MemoryStatus.CONFIRMED)
            .toList();
    return confirmed.stream()
        .sorted(
            Comparator.comparingInt((Memory memory) -> overlap(query, memory))
                .reversed()
                .thenComparing(Memory::updatedAt, Comparator.reverseOrder())
                .thenComparing(Memory::id))
        .limit(limit)
        .toList();
  }

  /** 单条确认记忆进入提示词的格式：类型、内容、来源讲述与原文引用。 */
  public static String format(Memory memory) {
    return "[" + typeLabel(memory.type()) + "] "
        + clean(memory.value())
        + " — 出处：讲述 "
        + memory.storyId()
        + "「"
        + clean(memory.quote())
        + "」";
  }

  private static int overlap(Set<String> query, Memory memory) {
    if (query.isEmpty()) {
      return 0;
    }
    Set<String> haystack = bigrams(memory.value() + memory.quote());
    int count = 0;
    for (String gram : query) {
      if (haystack.contains(gram)) {
        count++;
      }
    }
    return count;
  }

  private static Set<String> bigrams(String raw) {
    if (raw == null) {
      return Set.of();
    }
    String text = raw.replaceAll("\\s+", "").toLowerCase(Locale.ROOT);
    if (text.length() < 2) {
      return Set.of();
    }
    Set<String> grams = new HashSet<>();
    for (int i = 0; i < text.length() - 1; i++) {
      grams.add(text.substring(i, i + 2));
    }
    return grams;
  }

  private static String typeLabel(MemoryType type) {
    return switch (type) {
      case PERSON -> "人物";
      case PLACE -> "地点";
      case EVENT -> "事件";
      case QUESTION -> "未解问题";
    };
  }

  private static String clean(String raw) {
    return raw == null ? "" : raw.strip().replaceAll("\\s+", " ");
  }
}
