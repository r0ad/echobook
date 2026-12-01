package io.r0ad.echobook.domain.auth;

import io.r0ad.echobook.domain.user.User;

/** 令牌签发与校验端口。 */
public interface TokenService {

  IssuedToken issue(User user);

  VerifiedToken verify(String token);
}
