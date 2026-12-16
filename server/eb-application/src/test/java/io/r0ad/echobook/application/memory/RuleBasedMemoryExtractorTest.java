package io.r0ad.echobook.application.memory;

import static org.assertj.core.api.Assertions.assertThat;

import io.r0ad.echobook.domain.memory.CandidateMemory;
import io.r0ad.echobook.domain.memory.ExtractionInput;
import io.r0ad.echobook.domain.memory.MemoryType;
import java.util.List;
import org.junit.jupiter.api.Test;

class RuleBasedMemoryExtractorTest {

  private final RuleBasedMemoryExtractor extractor = new RuleBasedMemoryExtractor();

  @Test
  void extractsRelationsWithSentenceQuote() {
    List<CandidateMemory> result = extractor.extract(new ExtractionInput(
        "我的一生", "小时候父亲带我去城南电影院看电影。母亲在家做饭。"));

    assertThat(result)
        .filteredOn(c -> c.type() == MemoryType.PERSON)
        .extracting(CandidateMemory::value)
        .containsExactly("父亲", "母亲");
    assertThat(result)
        .filteredOn(c -> c.value().equals("父亲"))
        .singleElement()
        .satisfies(c -> assertThat(c.quote()).isEqualTo("小时候父亲带我去城南电影院看电影"));
  }

  @Test
  void extractsPlaceWithSuffixAndPrefix() {
    List<CandidateMemory> result = extractor.extract(new ExtractionInput(
        "我的一生", "小时候父亲带我去城南电影院看电影。"));

    assertThat(result)
        .filteredOn(c -> c.type() == MemoryType.PLACE)
        .extracting(CandidateMemory::value)
        .contains("城南电影院");
  }

  @Test
  void deduplicatesSameTypeAndValue() {
    List<CandidateMemory> result = extractor.extract(new ExtractionInput(
        "我的一生", "城南电影院很好。后来我又去了城南电影院。"));

    assertThat(result)
        .filteredOn(c -> c.type() == MemoryType.PLACE)
        .extracting(CandidateMemory::value)
        .containsExactly("城南电影院");
  }

  @Test
  void returnsEmptyForPlainText() {
    assertThat(extractor.extract(new ExtractionInput("我的一生", "今天天气不错。")))
        .isEmpty();
  }

  @Test
  void namedRelationUsesRelationAsStableSlotAndNameAsValue() {
    List<CandidateMemory> result = extractor.extract(new ExtractionInput(
        "我的一生", "我的父亲叫张伟。父亲是工人。"));

    assertThat(result)
        .filteredOn(c -> c.type() == MemoryType.PERSON && c.normalizedValue().equals("父亲"))
        .singleElement()
        .extracting(CandidateMemory::value)
        .isEqualTo("张伟");
  }

  @Test
  void birthYearUsesStableSlotAcrossPhrasings() {
    List<CandidateMemory> first = extractor.extract(new ExtractionInput("一", "我出生在1958年的春天。"));
    List<CandidateMemory> second = extractor.extract(new ExtractionInput("二", "材料上写的是出生于1960年。"));

    assertThat(first).filteredOn(c -> c.normalizedValue().equals("出生年份"))
        .singleElement().extracting(CandidateMemory::value).isEqualTo("1958年");
    assertThat(second).filteredOn(c -> c.normalizedValue().equals("出生年份"))
        .singleElement().extracting(CandidateMemory::value).isEqualTo("1960年");
  }

  @Test
  void birthplaceUsesStableSlotAndSkipsDuplicateGenericPlace() {
    List<CandidateMemory> first = extractor.extract(new ExtractionInput("一", "我出生在杭州的边上，家里还有个小院子。"));
    List<CandidateMemory> second = extractor.extract(new ExtractionInput("二", "母亲说老家在上海的郊区，后来搬走了。"));

    assertThat(first).filteredOn(c -> c.normalizedValue().equals("出生地"))
        .singleElement().extracting(CandidateMemory::value).isEqualTo("杭州");
    assertThat(first).filteredOn(c -> c.type() == MemoryType.PLACE && c.value().equals("杭州")).hasSize(1);
    assertThat(second).filteredOn(c -> c.normalizedValue().equals("出生地"))
        .singleElement().extracting(CandidateMemory::value).isEqualTo("上海");
  }

  @Test
  void capsCandidatesAtTwenty() {
    StringBuilder content = new StringBuilder();
    for (int i = 1; i <= 25; i++) {
      content.append("去过").append(i).append("号电影院。");
    }

    assertThat(extractor.extract(new ExtractionInput("我的一生", content.toString())))
        .hasSizeLessThanOrEqualTo(20);
  }
}
