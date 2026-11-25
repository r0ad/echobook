package io.r0ad.echobook.domain.memory;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.Instant;
import org.junit.jupiter.api.Test;

class MemoryTest {

  private static final Instant NOW = Instant.parse("2026-11-25T02:00:00Z");

  @Test
  void candidateStartsPendingAndNormalizesValue() {
    Memory memory = Memory.candidate(
        "m1", "b1", "s1", MemoryType.PLACE, "  城南电影院 ", "小时候常去城南电影院", NOW);

    assertThat(memory.status()).isEqualTo(MemoryStatus.PENDING);
    assertThat(memory.value()).isEqualTo("城南电影院");
    assertThat(memory.normalizedValue()).isEqualTo("城南电影院");
    assertThat(memory.createdAt()).isEqualTo(NOW);
    assertThat(memory.updatedAt()).isEqualTo(NOW);
  }

  @Test
  void normalizeCollapsesWhitespaceAndLowercasesAscii() {
    assertThat(Memory.normalizeValue("  Hello   World ")).isEqualTo("hello world");
    assertThat(Memory.normalizeValue("城南   电影院")).isEqualTo("城南 电影院");
  }

  @Test
  void statusTransitionsUpdateTimestamp() {
    Memory memory = Memory.candidate(
        "m1", "b1", "s1", MemoryType.PERSON, "父亲", "父亲带我去看电影", NOW);

    Memory confirmed = memory.withStatus(MemoryStatus.CONFIRMED, NOW.plusSeconds(5));

    assertThat(confirmed.status()).isEqualTo(MemoryStatus.CONFIRMED);
    assertThat(confirmed.updatedAt()).isEqualTo(NOW.plusSeconds(5));
    assertThat(memory.status()).isEqualTo(MemoryStatus.PENDING);
  }

  @Test
  void rejectsBlankOrTooLongFields() {
    assertThatThrownBy(() -> Memory.candidate("m1", "b1", "s1", MemoryType.PLACE, " ", "原文", NOW))
        .isInstanceOf(IllegalArgumentException.class);
    assertThatThrownBy(() -> Memory.candidate("m1", "b1", "s1", MemoryType.PLACE, "地点", " ", NOW))
        .isInstanceOf(IllegalArgumentException.class);
    assertThatThrownBy(() -> Memory.candidate(
        "m1", "b1", "s1", MemoryType.PLACE, "x".repeat(Memory.MAX_VALUE_LENGTH + 1), "原文", NOW))
        .isInstanceOf(IllegalArgumentException.class);
    assertThatThrownBy(() -> Memory.candidate(
        "m1", "b1", "s1", MemoryType.PLACE, "地点", "q".repeat(Memory.MAX_QUOTE_LENGTH + 1), NOW))
        .isInstanceOf(IllegalArgumentException.class);
  }
}
