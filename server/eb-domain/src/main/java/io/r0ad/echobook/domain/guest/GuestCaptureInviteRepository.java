package io.r0ad.echobook.domain.guest;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

public interface GuestCaptureInviteRepository {

  void save(GuestCaptureInvite invite);

  Optional<GuestCaptureInvite> findByTokenHash(String tokenHash);

  List<GuestCaptureInviteSummary> findActiveByBookId(String bookId, Instant now);

  boolean revoke(String id, String bookId, Instant now);
}
