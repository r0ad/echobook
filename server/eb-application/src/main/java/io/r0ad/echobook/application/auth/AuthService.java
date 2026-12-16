package io.r0ad.echobook.application.auth;

import io.r0ad.echobook.common.BusinessException;
import io.r0ad.echobook.common.ErrorCode;
import io.r0ad.echobook.application.audit.AuditService;
import io.r0ad.echobook.domain.auth.PasswordHasher;
import io.r0ad.echobook.domain.auth.TokenService;
import io.r0ad.echobook.domain.user.User;
import io.r0ad.echobook.domain.user.UserRepository;
import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.Instant;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;
import java.util.regex.Pattern;

/** 注册、登录与当前用户查询。密码只以哈希形式落库。 */
public class AuthService {

  private static final Pattern EMAIL = Pattern.compile("^[^@\\s]+@[^@\\s]+\\.[^@\\s]+$");
  private static final int MIN_PASSWORD = 8;
  private static final int MAX_PASSWORD_BYTES = 72;
  private static final int MAX_DISPLAY_NAME = 60;

  private final UserRepository users;
  private final PasswordHasher hasher;
  private final TokenService tokens;
  private final AuditService audits;
  private final Clock clock;

  public AuthService(
      UserRepository users, PasswordHasher hasher, TokenService tokens, AuditService audits, Clock clock) {
    this.users = Objects.requireNonNull(users);
    this.hasher = Objects.requireNonNull(hasher);
    this.tokens = Objects.requireNonNull(tokens);
    this.audits = Objects.requireNonNull(audits);
    this.clock = Objects.requireNonNull(clock);
  }

  public AuthenticatedUser register(String email, String password, String displayName) {
    String normalizedEmail = normalizeEmail(email);
    validatePassword(password);
    String name = displayName == null ? "" : displayName.strip();
    if (name.isEmpty()) {
      throw new BusinessException(ErrorCode.VALIDATION_FAILED, "请填写称呼");
    }
    if (name.length() > MAX_DISPLAY_NAME) {
      throw new BusinessException(ErrorCode.VALIDATION_FAILED, "称呼最多 60 个字");
    }
    if (users.findByEmail(normalizedEmail).isPresent()) {
      throw new BusinessException(ErrorCode.EMAIL_ALREADY_EXISTS);
    }

    User user = new User(
        UUID.randomUUID().toString(),
        normalizedEmail,
        name,
        Instant.now(clock),
        hasher.hash(password));
    users.save(user);
    return new AuthenticatedUser(user, tokens.issue(user));
  }

  public AuthenticatedUser login(String email, String password) {
    return login(email, password, null, null);
  }

  /** 登录请求的地址与设备信息仅用于安全审计，不参与身份判断。 */
  public AuthenticatedUser login(String email, String password, String ip, String userAgent) {
    String normalizedEmail = normalizeEmail(email);
    Optional<User> found = users.findByEmail(normalizedEmail);
    if (found.isEmpty()) {
      audits.record(
          "auth.login_failed", null, "account:unknown", ip, userAgent,
          Map.of("reason", "invalid_credentials"));
      throw new BusinessException(ErrorCode.UNAUTHENTICATED, "邮箱或密码不对");
    }
    User user = found.get();
    if (!user.hasPassword() || password == null || !hasher.matches(password, user.passwordHash())) {
      audits.record(
          "auth.login_failed", user.id(), "user:" + user.id(), ip, userAgent,
          Map.of("reason", "invalid_credentials"));
      throw new BusinessException(ErrorCode.UNAUTHENTICATED, "邮箱或密码不对");
    }
    AuthenticatedUser authenticated = new AuthenticatedUser(user, tokens.issue(user));
    audits.record("auth.login_succeeded", user.id(), "user:" + user.id(), ip, userAgent, Map.of());
    return authenticated;
  }

  public User requireUser(String userId) {
    return users.findById(userId)
        .orElseThrow(() -> new BusinessException(ErrorCode.UNAUTHENTICATED));
  }

  private static String normalizeEmail(String email) {
    String value = email == null ? "" : email.strip().toLowerCase(Locale.ROOT);
    if (!EMAIL.matcher(value).matches() || value.length() > 160) {
      throw new BusinessException(ErrorCode.VALIDATION_FAILED, "请输入有效的邮箱");
    }
    return value;
  }

  private static void validatePassword(String password) {
    if (password == null || password.length() < MIN_PASSWORD) {
      throw new BusinessException(ErrorCode.VALIDATION_FAILED, "密码至少 8 位");
    }
    if (password.getBytes(StandardCharsets.UTF_8).length > MAX_PASSWORD_BYTES) {
      throw new BusinessException(ErrorCode.VALIDATION_FAILED, "密码最多 72 字节");
    }
  }
}
