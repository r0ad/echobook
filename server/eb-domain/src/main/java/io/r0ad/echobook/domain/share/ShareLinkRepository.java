package io.r0ad.echobook.domain.share;

import java.util.Optional;
import java.time.Instant;

public interface ShareLinkRepository {
  void save(ShareLink link);

  Optional<ShareLink> findByTokenHash(String tokenHash);

  Optional<SharedDraft> readDraft(String bookId, String draftId);

  boolean revoke(String bookId, String id, Instant revokedAt);
}
