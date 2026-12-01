package io.r0ad.echobook.infrastructure.config;

import java.time.Duration;
import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties(prefix = "echobook.auth")
public class AuthProperties {

  /** HS256 密钥，至少 32 字节；生产必须由 ECHOBOOK_JWT_SECRET 注入。 */
  private String jwtSecret = "";

  private Duration tokenTtl = Duration.ofDays(7);

  /**
   * 仅供测试夹具使用的兼容开关：允许 X-Demo-User 指定用户。
   * 生产与 dev-lite 默认关闭；application-test.yml 显式打开以复用既有 E2E。
   */
  private boolean demoHeaderEnabled = false;

  public boolean isDemoHeaderEnabled() {
    return demoHeaderEnabled;
  }

  public void setDemoHeaderEnabled(boolean demoHeaderEnabled) {
    this.demoHeaderEnabled = demoHeaderEnabled;
  }

  public String getJwtSecret() {
    return jwtSecret;
  }

  public void setJwtSecret(String jwtSecret) {
    this.jwtSecret = jwtSecret;
  }

  public Duration getTokenTtl() {
    return tokenTtl;
  }

  public void setTokenTtl(Duration tokenTtl) {
    this.tokenTtl = tokenTtl;
  }
}
