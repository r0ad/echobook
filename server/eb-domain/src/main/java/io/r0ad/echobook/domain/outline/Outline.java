package io.r0ad.echobook.domain.outline;

import java.time.Instant;
import java.util.Comparator;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;

/** 一版目录快照：节点不可变，章节与缺口由节点派生。 */
public record Outline(String bookId, int version, List<OutlineNode> nodes, Instant createdAt) {

  public Outline {
    if (bookId == null || bookId.isBlank()) {
      throw new IllegalArgumentException("bookId required");
    }
    if (version < 1) {
      throw new IllegalArgumentException("version must be >= 1");
    }
    if (createdAt == null) {
      throw new IllegalArgumentException("createdAt required");
    }
    nodes = List.copyOf(nodes == null ? List.of() : nodes);
  }

  public List<OutlineNode> chapters() {
    return nodes.stream()
        .filter(n -> n.type() == OutlineNodeType.CHAPTER)
        .sorted(Comparator.comparingInt(OutlineNode::orderNo))
        .toList();
  }

  public List<OutlineNode> storiesOf(String chapterId) {
    return nodes.stream()
        .filter(n -> n.type() == OutlineNodeType.STORY && chapterId.equals(n.parentId()))
        .sorted(Comparator.comparingInt(OutlineNode::orderNo))
        .toList();
  }

  public Set<OutlineTheme> coveredThemes() {
    return nodes.stream()
        .filter(n -> n.type() == OutlineNodeType.CHAPTER)
        .map(OutlineNode::theme)
        .collect(Collectors.toCollection(LinkedHashSet::new));
  }

  public List<OutlineTheme> gaps() {
    Set<OutlineTheme> covered = coveredThemes();
    return OutlineTheme.ordered().stream().filter(t -> !covered.contains(t)).toList();
  }

  public List<String> storyIds() {
    return nodes.stream()
        .filter(n -> n.type() == OutlineNodeType.STORY)
        .sorted(Comparator.comparingInt(OutlineNode::orderNo))
        .map(OutlineNode::storyId)
        .toList();
  }
}
