package io.r0ad.echobook.infrastructure.ai;

import static org.assertj.core.api.Assertions.assertThat;

import io.r0ad.echobook.domain.memory.CandidateMemory;
import io.r0ad.echobook.domain.memory.ExtractionInput;
import io.r0ad.echobook.domain.memory.MemoryType;
import java.time.Duration;
import java.util.List;
import org.junit.jupiter.api.Test;

class LlmMemoryExtractorTest {

  private static final String STORY =
      "小时候，我跟着父亲去城南电影院看电影，那天下着小雨。母亲在家做饭，等我们回来。";

  private final AiProperties properties = properties();

  @Test
  void keepsOnlyCandidatesWithVerbatimQuotes() {
    String json =
        """
        {"memories":[
          {"type":"PERSON","value":"父亲","quote":"我跟着父亲去城南电影院"},
          {"type":"PLACE","value":"城南电影院","quote":"跟着父亲去城南电影院看电影"},
          {"type":"PERSON","value":"张三","quote":"张三是我朋友"}
        ]}
        """;
    LlmMemoryExtractor extractor = extractor(json);

    List<CandidateMemory> memories = extractor.extract(new ExtractionInput("我的一生", STORY));

    assertThat(memories).hasSize(2);
    assertThat(memories).extracting(CandidateMemory::value).containsExactly("父亲", "城南电影院");
    assertThat(memories.get(0).type()).isEqualTo(MemoryType.PERSON);
  }

  @Test
  void skipsUnknownType() {
    String json =
        """
        {"memories":[{"type":"COLOR","value":"蓝色","quote":"那天下着小雨"}]}
        """;
    List<CandidateMemory> memories =
        extractor(json).extract(new ExtractionInput("我的一生", STORY));

    assertThat(memories).isEmpty();
  }

  @Test
  void fallsBackToRulesOnInvalidJson() {
    List<CandidateMemory> memories =
        extractor("不是 JSON").extract(new ExtractionInput("我的一生", STORY));

    assertThat(memories).extracting(CandidateMemory::value).contains("父亲", "母亲");
  }

  @Test
  void fallsBackWhenClientThrows() {
    LlmMemoryExtractor extractor =
        new LlmMemoryExtractor(
            properties,
            (system, user, maxTokens) -> {
              throw new AiUnavailableException("timeout");
            });

    List<CandidateMemory> memories = extractor.extract(new ExtractionInput("我的一生", STORY));

    assertThat(memories).extracting(CandidateMemory::value).contains("父亲");
  }

  private LlmMemoryExtractor extractor(String answer) {
    return new LlmMemoryExtractor(properties, (system, user, maxTokens) -> answer);
  }

  private static AiProperties properties() {
    AiProperties properties = new AiProperties();
    properties.setBaseUrl("https://api.deepseek.com/v1");
    properties.setApiKey("test-key");
    properties.setModel("deepseek-v4-flash");
    properties.setTimeout(Duration.ofSeconds(2));
    return properties;
  }
}
