package io.r0ad.echobook.domain.auth;

import java.time.Instant;
import java.util.Objects;

public record IssuedToken(String token, Instant expiresAt) {

  public IssuedToken {
    Objects.requireNonNull(token, "token");
    if (token.isBlank()) {
      throw new IllegalArgumentException("token must not be blank");
    }
    Objects.requireNonNull(expiresAt, "expiresAt");
  }
}
