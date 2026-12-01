package io.r0ad.echobook.infrastructure.auth;

import io.r0ad.echobook.domain.auth.PasswordHasher;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;

/** BCrypt 密码哈希；cost 固定 10，salt 由实现内置随机生成。 */
public class BCryptPasswordHasher implements PasswordHasher {

  private final BCryptPasswordEncoder encoder = new BCryptPasswordEncoder(10);

  @Override
  public String hash(String rawPassword) {
    return encoder.encode(rawPassword);
  }

  @Override
  public boolean matches(String rawPassword, String hash) {
    if (rawPassword == null || hash == null || hash.isBlank()) {
      return false;
    }
    try {
      return encoder.matches(rawPassword, hash);
    } catch (IllegalArgumentException ex) {
      return false;
    }
  }
}
