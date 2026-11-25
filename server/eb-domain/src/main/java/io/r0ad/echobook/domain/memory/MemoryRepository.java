package io.r0ad.echobook.domain.memory;

import java.util.Collection;
import java.util.List;
import java.util.Optional;

public interface MemoryRepository {

  Memory save(Memory memory);

  Optional<Memory> findById(String id);

  Optional<Memory> findBySource(String storyId, MemoryType type, String normalizedValue);

  List<Memory> listByBook(String bookId, Collection<MemoryStatus> statuses);

  List<Memory> listByStory(String storyId);
}
