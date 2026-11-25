package io.r0ad.echobook.application.memory;

import io.r0ad.echobook.domain.memory.Memory;
import io.r0ad.echobook.domain.memory.MemoryRepository;
import io.r0ad.echobook.domain.memory.MemoryStatus;
import io.r0ad.echobook.domain.memory.MemoryType;
import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

public class InMemoryMemoryRepository implements MemoryRepository {

  private final Map<String, Memory> memories = new LinkedHashMap<>();

  @Override
  public Memory save(Memory memory) {
    memories.put(memory.id(), memory);
    return memory;
  }

  @Override
  public Optional<Memory> findById(String id) {
    return Optional.ofNullable(memories.get(id));
  }

  @Override
  public Optional<Memory> findBySource(String storyId, MemoryType type, String normalizedValue) {
    return memories.values().stream()
        .filter(m -> m.storyId().equals(storyId)
            && m.type() == type
            && m.normalizedValue().equals(normalizedValue))
        .findFirst();
  }

  @Override
  public List<Memory> listByBook(String bookId, Collection<MemoryStatus> statuses) {
    return memories.values().stream()
        .filter(m -> m.bookId().equals(bookId) && statuses.contains(m.status()))
        .toList();
  }

  @Override
  public List<Memory> listByStory(String storyId) {
    return new ArrayList<>(
        memories.values().stream().filter(m -> m.storyId().equals(storyId)).toList());
  }
}
