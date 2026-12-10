package io.r0ad.echobook.infrastructure.auth;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import io.r0ad.echobook.common.BusinessException;
import io.r0ad.echobook.common.ErrorCode;
import io.r0ad.echobook.domain.auth.PasswordHasher;
import io.r0ad.echobook.domain.auth.TokenService;
import io.r0ad.echobook.domain.user.User;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import org.junit.jupiter.api.Test;

class AuthAdaptersTest {

  // 不能用固定日期：7 天 TTL 会在写入日期后第 8 天自然过期，导致测试变成时间炸弹。
  private static final Instant NOW = Instant.now().minus(Duration.ofMinutes(1));
  private static final String SECRET = "test-secret-at-least-32-bytes-long!!";

  private final User user = new User("u1", "a@b.com", "演示", NOW);

  @Test
  void bcryptHashesAndMatchesWithoutPlaintext() {
    PasswordHasher hasher = new BCryptPasswordHasher();
    String hash = hasher.hash("password123");

    assertThat(hash).startsWith("$2");
    assertThat(hash).doesNotContain("password123");
    assertThat(hasher.matches("password123", hash)).isTrue();
    assertThat(hasher.matches("wrong", hash)).isFalse();
    assertThat(hasher.matches("x", null)).isFalse();
  }

  @Test
  void jwtRoundTripAndRejectsTampering() {
    TokenService tokens = new JjwtTokenService(SECRET, Duration.ofDays(7), Clock.fixed(NOW, ZoneOffset.UTC));
    var issued = tokens.issue(user);

    var verified = tokens.verify(issued.token());
    assertThat(verified.userId()).isEqualTo("u1");
    assertThat(verified.email()).isEqualTo("a@b.com");
    assertThat(issued.expiresAt()).isAfter(NOW);

    assertThatThrownBy(() -> tokens.verify(issued.token() + "x"))
        .isInstanceOf(BusinessException.class)
        .extracting(e -> ((BusinessException) e).errorCode())
        .isEqualTo(ErrorCode.TOKEN_INVALID);
  }

  @Test
  void verifyWithinValidityUsesInjectedClock() {
    TokenService issuer =
        new JjwtTokenService(SECRET, Duration.ofDays(7), Clock.fixed(NOW, ZoneOffset.UTC));
    String token = issuer.issue(user).token();

    TokenService oneDayLater =
        new JjwtTokenService(
            SECRET, Duration.ofDays(7), Clock.fixed(NOW.plus(Duration.ofDays(1)), ZoneOffset.UTC));

    var verified = oneDayLater.verify(token);
    assertThat(verified.userId()).isEqualTo("u1");
    assertThat(verified.email()).isEqualTo("a@b.com");
  }

  @Test
  void verifyAfterExpiryUsesInjectedClock() {
    TokenService issuer =
        new JjwtTokenService(SECRET, Duration.ofDays(7), Clock.fixed(NOW, ZoneOffset.UTC));
    String token = issuer.issue(user).token();

    TokenService eightDaysLater =
        new JjwtTokenService(
            SECRET, Duration.ofDays(7), Clock.fixed(NOW.plus(Duration.ofDays(8)), ZoneOffset.UTC));

    assertThatThrownBy(() -> eightDaysLater.verify(token))
        .isInstanceOf(BusinessException.class)
        .extracting(e -> ((BusinessException) e).errorCode())
        .isEqualTo(ErrorCode.TOKEN_INVALID);
  }

  @Test
  void expiredTokenIsRejected() {
    TokenService tokens = new JjwtTokenService(SECRET, Duration.ofSeconds(-1), Clock.fixed(NOW, ZoneOffset.UTC));
    String token = tokens.issue(user).token();

    assertThatThrownBy(() -> tokens.verify(token))
        .isInstanceOf(BusinessException.class)
        .extracting(e -> ((BusinessException) e).errorCode())
        .isEqualTo(ErrorCode.TOKEN_INVALID);
  }

  @Test
  void shortSecretIsRejected() {
    assertThatThrownBy(() -> new JjwtTokenService("short", Duration.ofDays(1), Clock.systemUTC()))
        .isInstanceOf(IllegalArgumentException.class);
  }
}
