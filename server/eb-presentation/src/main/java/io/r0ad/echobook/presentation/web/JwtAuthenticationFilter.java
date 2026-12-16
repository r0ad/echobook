package io.r0ad.echobook.presentation.web;

import tools.jackson.databind.ObjectMapper;
import io.r0ad.echobook.common.ApiResponse;
import io.r0ad.echobook.common.ErrorCode;
import io.r0ad.echobook.common.RequestContext;
import io.r0ad.echobook.domain.auth.TokenService;
import io.r0ad.echobook.domain.auth.VerifiedToken;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.Set;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

/** 解析 Bearer JWT 并写入 RequestContext；公开路径不校验。 */
@Component
@Order(Ordered.HIGHEST_PRECEDENCE + 20)
public class JwtAuthenticationFilter extends OncePerRequestFilter {

  private static final Set<String> PUBLIC_PATHS = Set.of(
      "/api/v1/auth/register",
      "/api/v1/auth/login",
      "/api/v1/auth/account/restore",
      "/api/v1/meta",
      "/api/v1/meta/",
      "/actuator/health",
      "/actuator/health/",
      "/actuator/info",
      "/error");

  private static final String BEARER = "Bearer ";

  private final TokenService tokens;
  private final ObjectMapper objectMapper;
  private final boolean demoHeaderEnabled;

  public JwtAuthenticationFilter(
      TokenService tokens,
      ObjectMapper objectMapper,
      @Value("${echobook.auth.demo-header-enabled:false}") boolean demoHeaderEnabled) {
    this.tokens = tokens;
    this.objectMapper = objectMapper;
    this.demoHeaderEnabled = demoHeaderEnabled;
  }

  @Override
  protected boolean shouldNotFilter(HttpServletRequest request) {
    return "OPTIONS".equalsIgnoreCase(request.getMethod())
        || PUBLIC_PATHS.contains(request.getRequestURI())
        || request.getRequestURI().startsWith("/api/v1/public/capture-invites/")
        || ("GET".equalsIgnoreCase(request.getMethod())
            && request.getRequestURI().startsWith("/s/"));
  }

  @Override
  protected void doFilterInternal(
      HttpServletRequest request, HttpServletResponse response, FilterChain chain)
      throws ServletException, IOException {
    String header = request.getHeader("Authorization");
    if (header == null || !header.startsWith(BEARER)) {
      if (demoHeaderEnabled && request.getHeader("X-Demo-User") != null) {
        chain.doFilter(request, response);
        return;
      }
      reject(response);
      return;
    }
    try {
      VerifiedToken token = tokens.verify(header.substring(BEARER.length()).strip());
      RequestContext.setUserId(token.userId());
      chain.doFilter(request, response);
    } catch (RuntimeException ex) {
      reject(response);
    } finally {
      RequestContext.setUserId(null);
    }
  }

  private void reject(HttpServletResponse response) throws IOException {
    RequestContext.setUserId(null);
    response.setStatus(ErrorCode.TOKEN_INVALID.httpStatus());
    response.setCharacterEncoding(StandardCharsets.UTF_8.name());
    response.setContentType(MediaType.APPLICATION_JSON_VALUE);
    objectMapper.writeValue(
        response.getWriter(), ApiResponse.error(ErrorCode.TOKEN_INVALID, null));
  }
}
