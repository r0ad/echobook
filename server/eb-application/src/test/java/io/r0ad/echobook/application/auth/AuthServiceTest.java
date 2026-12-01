package io.r0ad.echobook.application.auth;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import io.r0ad.echobook.common.BusinessException;
import io.r0ad.echobook.common.ErrorCode;
import io.r0ad.echobook.domain.auth.IssuedToken;
import io.r0ad.echobook.domain.auth.PasswordHasher;
import io.r0ad.echobook.domain.auth.TokenService;
import io.r0ad.echobook.domain.auth.VerifiedToken;
import io.r0ad.echobook.domain.user.User;
import io.r0ad.echobook.domain.user.UserRepository;
import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Optional;
import org.junit.jupiter.api.Test;

class AuthServiceTest {

  private static final Instant NOW = Instant.parse("2026-12-01T00:00:00Z");

  private final InMemoryUserRepository users = new InMemoryUserRepository();
  private final PasswordHasher hasher = new FakeHasher();
  private final TokenService tokens = new FakeTokens();
  private final AuthService service =
      new AuthService(users, hasher, tokens, java.time.Clock.fixed(NOW, java.time.ZoneOffset.UTC));

  @Test
  void registerNormalizesEmailAndIssuesToken() {
    var result = service.register("  Demo@EchoBook.local ", "password123", " 演示用户 ");

    assertThat(result.user().email()).isEqualTo("demo@echobook.local");
    assertThat(result.user().displayName()).isEqualTo("演示用户");
    assertThat(result.user().hasPassword()).isTrue();
    assertThat(result.token().token()).isEqualTo("token-" + result.user().id());
    assertThat(users.findByEmail("demo@echobook.local")).isPresent();
  }

  @Test
  void registerRejectsDuplicateEmail() {
    service.register("demo@echobook.local", "password123", "演示用户");

    assertThatThrownBy(() -> service.register("DEMO@echobook.local", "password456", "另一个"))
        .isInstanceOf(BusinessException.class)
        .extracting(e -> ((BusinessException) e).errorCode())
        .isEqualTo(ErrorCode.EMAIL_ALREADY_EXISTS);
  }

  @Test
  void registerRejectsInvalidEmailAndWeakPassword() {
    assertThatThrownBy(() -> service.register("not-an-email", "password123", "演示"))
        .isInstanceOf(BusinessException.class)
        .extracting(e -> ((BusinessException) e).errorCode())
        .isEqualTo(ErrorCode.VALIDATION_FAILED);

    assertThatThrownBy(() -> service.register("a@b.com", "short", "演示"))
        .isInstanceOf(BusinessException.class)
        .extracting(e -> ((BusinessException) e).errorCode())
        .isEqualTo(ErrorCode.VALIDATION_FAILED);

    assertThatThrownBy(() -> service.register("a@b.com", "x".repeat(73), "演示"))
        .isInstanceOf(BusinessException.class)
        .extracting(e -> ((BusinessException) e).errorCode())
        .isEqualTo(ErrorCode.VALIDATION_FAILED);
  }

  @Test
  void loginSucceedsWithCorrectPassword() {
    var registered = service.register("demo@echobook.local", "password123", "演示用户");

    var logged = service.login("DEMO@echobook.local", "password123");

    assertThat(logged.user().id()).isEqualTo(registered.user().id());
    assertThat(logged.token().token()).isNotBlank();
  }

  @Test
  void loginWrongPasswordAndUnknownEmailAreIndistinguishable() {
    service.register("demo@echobook.local", "password123", "演示用户");

    assertThatThrownBy(() -> service.login("demo@echobook.local", "wrong-password"))
        .isInstanceOf(BusinessException.class)
        .extracting(e -> ((BusinessException) e).errorCode())
        .isEqualTo(ErrorCode.UNAUTHENTICATED);

    assertThatThrownBy(() -> service.login("nobody@echobook.local", "password123"))
        .isInstanceOf(BusinessException.class)
        .extracting(e -> ((BusinessException) e).errorCode())
        .isEqualTo(ErrorCode.UNAUTHENTICATED);
  }

  private static final class FakeHasher implements PasswordHasher {
    @Override
    public String hash(String rawPassword) {
      return "h:" + rawPassword;
    }

    @Override
    public boolean matches(String rawPassword, String hash) {
      return ("h:" + rawPassword).equals(hash);
    }
  }

  private static final class FakeTokens implements TokenService {
    @Override
    public IssuedToken issue(User user) {
      return new IssuedToken("token-" + user.id(), NOW.plusSeconds(3600));
    }

    @Override
    public VerifiedToken verify(String token) {
      throw new UnsupportedOperationException();
    }
  }

  private static final class InMemoryUserRepository implements UserRepository {
    private final Map<String, User> byEmail = new LinkedHashMap<>();

    @Override
    public Optional<User> findById(String userId) {
      return byEmail.values().stream().filter(u -> u.id().equals(userId)).findFirst();
    }

    @Override
    public Optional<User> findByEmail(String email) {
      return Optional.ofNullable(byEmail.get(email));
    }

    @Override
    public void save(User user) {
      byEmail.put(user.email(), user);
    }
  }
}
