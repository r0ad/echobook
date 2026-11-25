package io.r0ad.echobook.domain.memory;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import org.junit.jupiter.api.Test;

class MemoryExtractionTest {

  @Test
  void candidateNormalizesValueAndTrimsQuote() {
    CandidateMemory candidate =
        new CandidateMemory(MemoryType.PLACE, "  城南电影院 ", " 小时候常去城南电影院 ");

    assertThat(candidate.value()).isEqualTo("城南电影院");
    assertThat(candidate.normalizedValue()).isEqualTo("城南电影院");
    assertThat(candidate.quote()).isEqualTo("小时候常去城南电影院");
  }

  @Test
  void candidateRejectsBlankFields() {
    assertThatThrownBy(() -> new CandidateMemory(MemoryType.PERSON, " ", "原文"))
        .isInstanceOf(IllegalArgumentException.class);
    assertThatThrownBy(() -> new CandidateMemory(MemoryType.PERSON, "父亲", " "))
        .isInstanceOf(IllegalArgumentException.class);
  }

  @Test
  void extractionInputRequiresStoryContent() {
    assertThatThrownBy(() -> new ExtractionInput("我的一生", " "))
        .isInstanceOf(IllegalArgumentException.class);
  }
}
