package io.r0ad.echobook.infrastructure.ai;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

class AiPropertiesRuntimeStatusTest {

  @Test
  void followsAiPropertiesForAvailabilityCombinations() {
    AiProperties properties = new AiProperties();
    AiPropertiesRuntimeStatus status = new AiPropertiesRuntimeStatus(properties);
    assertThat(status.usable()).isFalse();

    properties.setApiKey("test-key");
    assertThat(status.usable()).isTrue();
    assertThat(status.model()).isEqualTo("deepseek-v4-flash");

    properties.setApiKey("   ");
    assertThat(status.usable()).isFalse();

    properties.setApiKey("test-key");
    properties.setBaseUrl("");
    assertThat(status.usable()).isFalse();

    properties.setBaseUrl("https://example.invalid/v1");
    properties.setEnabled(false);
    assertThat(status.usable()).isFalse();

    properties.setEnabled(true);
    properties.setModel("custom-model");
    assertThat(status.usable()).isTrue();
    assertThat(status.model()).isEqualTo("custom-model");
  }
}
