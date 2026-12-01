package io.r0ad.echobook.presentation.api;

import io.r0ad.echobook.application.auth.AuthenticatedUser;
import io.r0ad.echobook.domain.user.User;
import java.time.Instant;

public record AuthView(String token, Instant expiresAt, UserView user) {

  public static AuthView of(AuthenticatedUser authenticated) {
    User user = authenticated.user();
    return new AuthView(
        authenticated.token().token(),
        authenticated.token().expiresAt(),
        new UserView(user.id(), user.email(), user.displayName()));
  }

  public record UserView(String id, String email, String displayName) {
    public static UserView of(User user) {
      return new UserView(user.id(), user.email(), user.displayName());
    }
  }
}
