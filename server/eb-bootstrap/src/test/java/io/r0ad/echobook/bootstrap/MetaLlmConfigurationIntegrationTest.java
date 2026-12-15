package io.r0ad.echobook.bootstrap;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.hasItem;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import io.r0ad.echobook.domain.conversation.ReplyGenerator;
import io.r0ad.echobook.infrastructure.ai.LlmReplyGenerator;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.web.servlet.MockMvc;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@TestPropertySource(properties = "echobook.ai.api-key=test-key")
class MetaLlmConfigurationIntegrationTest {

  @Autowired private MockMvc mockMvc;
  @Autowired private ReplyGenerator replyGenerator;

  @Test
  void reportsLlmWhenOnlyApiKeyIsConfiguredAndUsesDefaultEndpoint() throws Exception {
    assertThat(replyGenerator).isInstanceOf(LlmReplyGenerator.class);

    mockMvc
        .perform(get("/api/v1/meta"))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.data.ai.mode").value("llm"))
        .andExpect(jsonPath("$.data.ai.model").value("deepseek-v4-flash"))
        .andExpect(jsonPath("$.data.capabilities", hasItem("ai")))
        .andExpect(jsonPath("$.data.ai.apiKey").doesNotExist())
        .andExpect(jsonPath("$.data.ai.baseUrl").doesNotExist());
  }
}
