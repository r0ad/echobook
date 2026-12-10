package io.r0ad.echobook.infrastructure.auth;

import io.jsonwebtoken.Claims;
import io.jsonwebtoken.JwtException;
import io.jsonwebtoken.Jwts;
import io.r0ad.echobook.common.BusinessException;
import io.r0ad.echobook.common.ErrorCode;
import io.r0ad.echobook.domain.auth.IssuedToken;
import io.r0ad.echobook.domain.auth.TokenService;
import io.r0ad.echobook.domain.auth.VerifiedToken;
import io.r0ad.echobook.domain.user.User;
import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Date;
import javax.crypto.SecretKey;
import javax.crypto.spec.SecretKeySpec;

/** HS256 JWT：subject=userId，claim=email；过期或篡改统一抛 TOKEN_INVALID。 */
public class JjwtTokenService implements TokenService {

  private final SecretKey key;
  private final Duration ttl;
  private final Clock clock;

  public JjwtTokenService(String secret, Duration ttl, Clock clock) {
    if (secret == null || secret.getBytes(StandardCharsets.UTF_8).length < 32) {
      throw new IllegalArgumentException("JWT secret must be at least 32 bytes");
    }
    this.key = new SecretKeySpec(secret.getBytes(StandardCharsets.UTF_8), "HmacSHA256");
    this.ttl = ttl;
    this.clock = clock;
  }

  @Override
  public IssuedToken issue(User user) {
    Instant now = Instant.now(clock);
    Instant expiresAt = now.plus(ttl);
    String token = Jwts.builder()
        .subject(user.id())
        .claim("email", user.email())
        .issuedAt(Date.from(now))
        .expiration(Date.from(expiresAt))
        .signWith(key)
        .compact();
    return new IssuedToken(token, expiresAt);
  }

  @Override
  public VerifiedToken verify(String token) {
    if (token == null || token.isBlank()) {
      throw new BusinessException(ErrorCode.TOKEN_INVALID);
    }
    try {
      Claims claims = Jwts.parser()
          .verifyWith(key)
          .clock(() -> Date.from(Instant.now(clock)))
          .build()
          .parseSignedClaims(token)
          .getPayload();
      String userId = claims.getSubject();
      String email = claims.get("email", String.class);
      if (userId == null || userId.isBlank() || email == null) {
        throw new BusinessException(ErrorCode.TOKEN_INVALID);
      }
      return new VerifiedToken(userId, email);
    } catch (JwtException | IllegalArgumentException ex) {
      throw new BusinessException(ErrorCode.TOKEN_INVALID);
    }
  }
}
