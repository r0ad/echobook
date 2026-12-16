package io.r0ad.echobook.presentation.web;

import io.r0ad.echobook.common.BusinessException;
import io.r0ad.echobook.common.ErrorCode;
import io.r0ad.echobook.common.RequestContext;
import io.r0ad.echobook.domain.user.User;
import io.r0ad.echobook.domain.user.UserRepository;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

/** 从 JWT 过滤器写入的 RequestContext 取当前用户；请求头身份仅在测试兼容开关下生效。 */
@Component
public class CurrentUserResolver {

  private final UserRepository users;
  private final boolean demoHeaderEnabled;

  public CurrentUserResolver(
      UserRepository users,
      @Value("${echobook.auth.demo-header-enabled:false}") boolean demoHeaderEnabled) {
    this.users = users;
    this.demoHeaderEnabled = demoHeaderEnabled;
  }

  public User resolve(HttpServletRequest request) {
    String userId = RequestContext.currentUserId();
    if (userId != null && !userId.isBlank()) {
      return activeUser(users.findById(userId)
          .orElseThrow(() -> new BusinessException(ErrorCode.UNAUTHENTICATED, "用户不存在")));
    }
    if (demoHeaderEnabled) {
      String email = request.getHeader("X-Demo-User");
      if (email != null && !email.isBlank()) {
        return activeUser(users.findByEmail(email.strip())
            .orElseThrow(() -> new BusinessException(ErrorCode.UNAUTHENTICATED, "用户不存在")));
      }
    }
    throw new BusinessException(ErrorCode.TOKEN_INVALID);
  }

  private static User activeUser(User user) {
    if (!user.isActive()) {
      throw new BusinessException(ErrorCode.TOKEN_INVALID);
    }
    return user;
  }
}
