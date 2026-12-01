package io.r0ad.echobook.application.auth;

import io.r0ad.echobook.domain.auth.IssuedToken;
import io.r0ad.echobook.domain.user.User;

public record AuthenticatedUser(User user, IssuedToken token) {
}
