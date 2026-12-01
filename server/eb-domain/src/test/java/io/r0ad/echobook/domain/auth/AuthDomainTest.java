package io.r0ad.echobook.domain.auth;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import io.r0ad.echobook.domain.user.User;
import java.time.Instant;
import org.junit.jupiter.api.Test;

class AuthDomainTest {

  private static final Instant NOW = Instant.parse("2026-12-01T00:00:00Z");

  @Test
  void passwordHashRejectsBlankAndTooLong() {
    assertThatThrownBy(() -> new PasswordHash(" "))
        .isInstanceOf(IllegalArgumentException.class);
    assertThatThrownBy(() -> new PasswordHash("x".repeat(101)))
        .isInstanceOf(IllegalArgumentException.class);
    assertThat(new PasswordHash("$2a$10$abc").value()).isEqualTo("$2a$10$abc");
  }

  @Test
  void issuedTokenRejectsBlankToken() {
    assertThatThrownBy(() -> new IssuedToken(" ", NOW))
        .isInstanceOf(IllegalArgumentException.class);
  }

  @Test
  void verifiedTokenRequiresBothFields() {
    assertThatThrownBy(() -> new VerifiedToken(null, "a@b.com"))
        .isInstanceOf(NullPointerException.class);
    assertThat(new VerifiedToken("u1", "a@b.com").email()).isEqualTo("a@b.com");
  }

  @Test
  void userWithoutHashCannotLogin() {
    User legacy = new User("u1", "a@b.com", "演示", NOW);
    assertThat(legacy.hasPassword()).isFalse();
    assertThat(legacy.withPasswordHash("h").hasPassword()).isTrue();
    assertThat(legacy.passwordHash()).isNull();
  }
}
