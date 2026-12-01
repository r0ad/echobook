package io.r0ad.echobook.infrastructure.ai;

import java.time.Duration;
import org.springframework.boot.context.properties.ConfigurationProperties;

/** AI 端点配置：任何 OpenAI 兼容服务都可指向，缺省不配 key 时走 stub。 */
@ConfigurationProperties(prefix = "echobook.ai")
public class AiProperties {

  /** 例如 https://api.deepseek.com/v1 ；留空或 key 为空时用 StubReplyGenerator。 */
  private String baseUrl = "https://api.deepseek.com/v1";

  private String apiKey = "";

  private String model = "deepseek-v4-flash";

  private Duration timeout = Duration.ofSeconds(8);

  /** 成稿可能更长，单独给更宽的读超时。 */
  private Duration draftTimeout = Duration.ofSeconds(20);

  private boolean enabled = true;

  public String getBaseUrl() {
    return baseUrl;
  }

  public void setBaseUrl(String baseUrl) {
    this.baseUrl = baseUrl;
  }

  public String getApiKey() {
    return apiKey;
  }

  public void setApiKey(String apiKey) {
    this.apiKey = apiKey;
  }

  public String getModel() {
    return model;
  }

  public void setModel(String model) {
    this.model = model;
  }

  public Duration getTimeout() {
    return timeout;
  }

  public void setTimeout(Duration timeout) {
    this.timeout = timeout;
  }

  public Duration getDraftTimeout() {
    return draftTimeout;
  }

  public void setDraftTimeout(Duration draftTimeout) {
    this.draftTimeout = draftTimeout;
  }

  public boolean isEnabled() {
    return enabled;
  }

  public void setEnabled(boolean enabled) {
    this.enabled = enabled;
  }

  public boolean usable() {
    return enabled
        && apiKey != null
        && !apiKey.isBlank()
        && baseUrl != null
        && !baseUrl.isBlank();
  }
}
