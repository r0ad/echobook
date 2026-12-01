package io.r0ad.echobook.domain.auth;

/** 密码哈希与校验端口。 */
public interface PasswordHasher {

  String hash(String rawPassword);

  boolean matches(String rawPassword, String hash);
}
