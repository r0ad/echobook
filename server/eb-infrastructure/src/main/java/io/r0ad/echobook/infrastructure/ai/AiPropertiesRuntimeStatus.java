package io.r0ad.echobook.infrastructure.ai;

import io.r0ad.echobook.application.ai.AiRuntimeStatus;
import org.springframework.stereotype.Component;

/** 与 ApplicationConfig 装配生成器使用同一份 AiProperties，避免状态判断与实际运行不一致。 */
@Component
public class AiPropertiesRuntimeStatus implements AiRuntimeStatus {

  private final AiProperties properties;

  public AiPropertiesRuntimeStatus(AiProperties properties) {
    this.properties = properties;
  }

  @Override
  public boolean usable() {
    return properties.usable();
  }

  @Override
  public String model() {
    return properties.getModel();
  }
}
