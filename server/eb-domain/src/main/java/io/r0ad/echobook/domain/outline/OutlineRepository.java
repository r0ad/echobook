package io.r0ad.echobook.domain.outline;

import java.util.Optional;

public interface OutlineRepository {

  void save(Outline outline);

  Optional<Outline> find(String bookId, int version);

  Optional<Outline> findLatest(String bookId);

  int nextVersion(String bookId);
}
