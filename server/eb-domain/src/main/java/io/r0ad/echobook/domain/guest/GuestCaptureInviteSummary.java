package io.r0ad.echobook.domain.guest;

import java.time.Instant;
import java.util.Objects;

/** A safe management view of an active invitation; it deliberately has no token or digest. */
public record GuestCaptureInviteSummary(String id, Instant createdAt, Instant expiresAt) {

  public GuestCaptureInviteSummary {
    Objects.requireNonNull(id, "id");
    Objects.requireNonNull(createdAt, "createdAt");
    Objects.requireNonNull(expiresAt, "expiresAt");
  }
}
