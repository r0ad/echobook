package io.r0ad.echobook.presentation.web;

import io.r0ad.echobook.common.BusinessException;
import io.r0ad.echobook.common.ErrorCode;
import io.r0ad.echobook.domain.user.User;
import io.r0ad.echobook.domain.user.UserRepository;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.stereotype.Component;

/**
 * P0 的鉴权占位：从 X-Demo-User 解析用户，缺省使用种子用户。
 * 接入 Sa-Token 时只替换本类。
 */
@Component
public class CurrentUserResolver {

  public static final String HEADER = "X-Demo-User";
  public static final String DEFAULT_EMAIL = "demo@echobook.local";

  private final UserRepository users;

  public CurrentUserResolver(UserRepository users) {
    this.users = users;
  }

  public User resolve(HttpServletRequest request) {
    String email = request.getHeader(HEADER);
    if (email == null || email.isBlank()) {
      email = DEFAULT_EMAIL;
    }
    return users.findByEmail(email.strip())
        .orElseThrow(() -> new BusinessException(ErrorCode.UNAUTHENTICATED, "用户不存在"));
  }
}
