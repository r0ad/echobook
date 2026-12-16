package io.r0ad.echobook.domain.draft;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

class FactCheckerTest {

  @Test
  void extractsSupportedYearFromChineseSource() {
    var facts = FactChecker.check("那是1983年的冬天，父亲带我去了城南电影院。", "一九八三年冬天很冷，父亲抱着我去看电影。");

    assertThat(facts).anySatisfy(fact -> {
      assertThat(fact.type()).isEqualTo(FactType.YEAR);
      assertThat(fact.status()).isEqualTo(FactStatus.SUPPORTED);
    });
    assertThat(facts).filteredOn(fact -> fact.type() == FactType.YEAR)
        .extracting(ExtractedFact::value).containsExactly("1983年");
  }

  @Test
  void marksUnsupportedNumberQuantityAndDate() {
    var facts = FactChecker.check("他借给我三百块，还约我5月6日见面。", "那天他来看我，坐了很久。");

    assertThat(facts).anySatisfy(fact -> {
      assertThat(fact.value()).contains("三百");
      assertThat(fact.status()).isEqualTo(FactStatus.UNSUPPORTED);
      assertThat(fact.evidence()).isNotBlank();
    });
    assertThat(facts).anySatisfy(fact -> {
      assertThat(fact.type()).isEqualTo(FactType.DATE);
      assertThat(fact.value()).isEqualTo("5月6日");
      assertThat(fact.status()).isEqualTo(FactStatus.UNSUPPORTED);
    });
  }

  @Test
  void extractsPersonPlaceAndOrganization() {
    var facts = FactChecker.check("王老师说，张明在城南电影院旁的红星机械厂上班。", "王老师讲过，张明在城南电影院旁的红星机械厂上班。");

    assertThat(facts).extracting(ExtractedFact::type)
        .contains(FactType.PERSON, FactType.PLACE, FactType.ORGANIZATION);
    assertThat(facts).allMatch(fact -> fact.status() == FactStatus.SUPPORTED);
    assertThat(facts).filteredOn(fact -> fact.type() == FactType.PERSON)
        .extracting(ExtractedFact::value).contains("王老师", "张明");
    assertThat(facts).filteredOn(fact -> fact.type() == FactType.PLACE)
        .extracting(ExtractedFact::value).contains("城南电影院");
    assertThat(facts).filteredOn(fact -> fact.type() == FactType.ORGANIZATION)
        .extracting(ExtractedFact::value).contains("红星机械厂");
  }

  @Test
  void supportedIsLiteralOnlyAndNotFoundValueIsUnsupported() {
    var facts = FactChecker.check("我们住在北京，后来去了上海。", "我们住在北京，后来去了广州。");

    assertThat(facts).filteredOn(fact -> fact.value().equals("北京"))
        .singleElement().extracting(ExtractedFact::status).isEqualTo(FactStatus.SUPPORTED);
    assertThat(facts).filteredOn(fact -> fact.value().equals("上海"))
        .singleElement().extracting(ExtractedFact::status).isEqualTo(FactStatus.UNSUPPORTED);
  }

  @Test
  void unsupportedParagraphWithoutNamedEntityGetsStatementFallback() {
    var facts = FactChecker.check("那年冬天格外漫长，[待确认]", "那年夏天很短。");

    assertThat(facts).hasSize(1);
    assertThat(facts.get(0).type()).isEqualTo(FactType.STATEMENT);
    assertThat(facts.get(0).status()).isEqualTo(FactStatus.UNSUPPORTED);
  }

  @Test
  void exactExcerptWithNoExtractableFactIsClean() {
    var facts = FactChecker.check("那年夏天很短。", "那年夏天很短。");

    assertThat(facts).isEmpty();
    assertThat(FactChecker.isVerbatim("那年夏天很短。", "那年夏天很短。")).isTrue();
  }

  @Test
  void extractionIsDeterministic() {
    String text = "1983年，王老师在红星机械厂借给我五块钱。";
    assertThat(FactChecker.check(text, "一九八三年王老师在厂里")).isEqualTo(FactChecker.check(text, "一九八三年王老师在厂里"));
  }
}
