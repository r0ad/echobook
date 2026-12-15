package io.r0ad.echobook.infrastructure.render;

import static org.assertj.core.api.Assertions.assertThat;

import io.r0ad.echobook.application.render.PreviewBook;
import io.r0ad.echobook.application.render.PreviewChapter;
import io.r0ad.echobook.application.render.PreviewResult;
import io.r0ad.echobook.application.render.PreviewStory;
import java.io.IOException;
import java.util.List;
import org.apache.pdfbox.Loader;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.text.PDFTextStripper;
import org.junit.jupiter.api.Test;

class PdfBoxPreviewRendererTest {

  @Test
  void rendersCoverTocAndChapters() throws IOException {
    PreviewBook book = new PreviewBook(
        "我的一生",
        "口述回忆录",
        "给家人留一份可以翻开的人生",
        List.of(
            new PreviewChapter("童年", "童年", List.of(
                new PreviewStory("小时候，我跟着父亲去城南电影院",
                    List.of("小时候，我跟着父亲去城南电影院看电影，那天下着小雨。"), 0))),
            new PreviewChapter("职业", "职业", List.of(
                new PreviewStory("进厂当了工人",
                    List.of("进厂当了工人，跟着师傅学车床，一干就是十年。"), 0)))));

    PreviewResult result = new PdfBoxPreviewRenderer().render(book);

    assertThat(result.pdf()).isNotEmpty();
    assertThat(new String(result.pdf(), 0, 5)).isEqualTo("%PDF-");
    assertThat(result.pages()).isGreaterThanOrEqualTo(4);

    try (PDDocument document = Loader.loadPDF(result.pdf())) {
      assertThat(document.getNumberOfPages()).isEqualTo(result.pages());
      String text = new PDFTextStripper().getText(document);
      assertThat(text).contains("我的一生");
      assertThat(text).contains("目录");
      assertThat(text).contains("童年");
      assertThat(text).contains("城南电影院");
      assertThat(text).contains("职业");
      assertThat(text).contains("学车床");
    }
  }
}
