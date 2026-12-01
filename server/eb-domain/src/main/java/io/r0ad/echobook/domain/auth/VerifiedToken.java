package io.r0ad.echobook.domain.auth;

import java.util.Objects;

public record VerifiedToken(String userId, String email) {

  public VerifiedToken {
    Objects.requireNonNull(userId, "userId");
    Objects.requireNonNull(email, "email");
  }
}
