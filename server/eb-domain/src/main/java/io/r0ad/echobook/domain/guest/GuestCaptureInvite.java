package io.r0ad.echobook.domain.guest;

import java.time.Instant;
import java.util.Objects;

/** A time-limited, reusable invitation to add a story without an account. */
public record GuestCaptureInvite(
    String id,
    String bookId,
    String tokenHash,
    String createdBy,
    Instant createdAt,
    Instant expiresAt) {

  public GuestCaptureInvite {
    Objects.requireNonNull(id, "id");
    Objects.requireNonNull(bookId, "bookId");
    Objects.requireNonNull(tokenHash, "tokenHash");
    Objects.requireNonNull(createdBy, "createdBy");
    Objects.requireNonNull(createdAt, "createdAt");
    Objects.requireNonNull(expiresAt, "expiresAt");
  }

  public boolean activeAt(Instant now) {
    return now.isBefore(expiresAt);
  }
}
