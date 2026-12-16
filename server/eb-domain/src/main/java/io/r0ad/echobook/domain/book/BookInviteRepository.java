package io.r0ad.echobook.domain.book;

import java.time.Instant;
import java.util.Optional;

public interface BookInviteRepository {
  void save(BookInvite invite);

  Optional<BookInvite> findByTokenHash(String tokenHash);

  /** 仅当邀请未接受且未过期时原子标记为已接受。 */
  boolean markAccepted(String id, String userId, Instant now);
}
