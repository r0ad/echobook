package io.r0ad.echobook.application.outline;

import static org.assertj.core.api.Assertions.assertThat;

import io.r0ad.echobook.domain.outline.OutlineTheme;
import org.junit.jupiter.api.Test;

class KeywordOutlineThemeClassifierTest {

  private final KeywordOutlineThemeClassifier classifier = new KeywordOutlineThemeClassifier();

  @Test
  void parentsWinWhenFamilyWordsDominate() {
    assertThat(classifier.classify("母亲在灶台前做饭，父亲在院子里劈柴。"))
        .isEqualTo(OutlineTheme.PARENTS);
  }

  @Test
  void childhoodFromPlayWords() {
    assertThat(classifier.classify("放牛的时候，我和玩伴在田埂上跑。"))
        .isEqualTo(OutlineTheme.CHILDHOOD);
  }

  @Test
  void schoolingFromSchoolWords() {
    assertThat(classifier.classify("在镇上的中学读书，班主任很严。"))
        .isEqualTo(OutlineTheme.SCHOOLING);
  }

  @Test
  void careerFromWorkWords() {
    assertThat(classifier.classify("进厂当了工人，跟着师傅学车床。"))
        .isEqualTo(OutlineTheme.CAREER);
  }

  @Test
  void eraFromTicketWords() {
    assertThat(classifier.classify("粮票和布票都收在抽屉里。"))
        .isEqualTo(OutlineTheme.ERA);
  }

  @Test
  void mostHitsWinsOverOrder() {
    assertThat(classifier.classify("母亲说，做人要本分。"))
        .isEqualTo(OutlineTheme.FAMILY_VALUES);
  }

  @Test
  void unmatchedFallsIntoUnsorted() {
    assertThat(classifier.classify("今天天气不错，出门走了走。"))
        .isEqualTo(OutlineTheme.UNSORTED);
  }

  @Test
  void blankFallsIntoUnsorted() {
    assertThat(classifier.classify("  ")).isEqualTo(OutlineTheme.UNSORTED);
  }
}
