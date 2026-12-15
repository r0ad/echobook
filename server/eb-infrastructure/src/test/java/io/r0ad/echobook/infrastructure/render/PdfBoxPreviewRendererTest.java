package io.r0ad.echobook.infrastructure.render;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.within;

import io.r0ad.echobook.application.render.PreviewBook;
import io.r0ad.echobook.application.render.PreviewChapter;
import io.r0ad.echobook.application.render.PreviewResult;
import io.r0ad.echobook.application.render.PreviewStory;
import java.io.IOException;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.apache.pdfbox.Loader;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.text.PDFTextStripper;
import org.apache.pdfbox.text.TextPosition;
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

  @Test
  void preservesLineBreaksAndSeparatesParagraphsWithVisibleGap() throws IOException {
    PreviewBook book = new PreviewBook(
        "我的一生",
        "口述回忆录",
        null,
        List.of(
            new PreviewChapter("童年", "童年", List.of(
                new PreviewStory(
                    "雨中的电影院",
                    List.of(
                        "第一段第一行。\n第一段第二行。\n第一段第三行。",
                        "第二段第一行。",
                        "第三段第一行。\n\n第三段空行之后。",
                        "第四段最后一行。"),
                    0)))));

    PreviewResult result = new PdfBoxPreviewRenderer().render(book);

    try (PDDocument document = Loader.loadPDF(result.pdf())) {
      List<PositionedLine> lines = captureLines(document);
      PositionedLine p1l1 = lineContaining(lines, "第一段第一行。");
      PositionedLine p1l2 = lineContaining(lines, "第一段第二行。");
      PositionedLine p1l3 = lineContaining(lines, "第一段第三行。");
      PositionedLine p2l1 = lineContaining(lines, "第二段第一行。");
      PositionedLine p3l1 = lineContaining(lines, "第三段第一行。");
      PositionedLine p3l2 = lineContaining(lines, "第三段空行之后。");
      PositionedLine p4l1 = lineContaining(lines, "第四段最后一行。");

      assertThat(List.of(p1l1, p1l2, p1l3, p2l1, p3l1, p3l2, p4l1))
          .extracting(PositionedLine::text)
          .containsExactly(
              "第一段第一行。",
              "第一段第二行。",
              "第一段第三行。",
              "第二段第一行。",
              "第三段第一行。",
              "第三段空行之后。",
              "第四段最后一行。");

      float withinFirst = p1l2.y() - p1l1.y();
      float withinSecond = p1l3.y() - p1l2.y();
      float betweenFirstSecond = p2l1.y() - p1l3.y();
      float betweenSecondThird = p3l1.y() - p2l1.y();
      float acrossEmptyLogicalLine = p3l2.y() - p3l1.y();
      float betweenThirdFourth = p4l1.y() - p3l2.y();

      assertThat(withinFirst).isCloseTo(17f, within(0.5f));
      assertThat(withinSecond).isCloseTo(17f, within(0.5f));
      assertThat(betweenFirstSecond).isCloseTo(25f, within(0.5f));
      assertThat(betweenSecondThird).isCloseTo(25f, within(0.5f));
      assertThat(acrossEmptyLogicalLine).isCloseTo(34f, within(0.5f));
      assertThat(betweenThirdFourth).isCloseTo(25f, within(0.5f));
      assertThat(betweenFirstSecond).isGreaterThan(withinFirst + 4f);
      assertThat(acrossEmptyLogicalLine).isGreaterThan(withinFirst + 4f);
    }
  }

  @Test
  void pageBreakStartsNextParagraphAtTopWithoutParagraphGap() throws IOException {
    List<String> paragraphs = new ArrayList<>();
    for (int index = 0; index < 70; index++) {
      paragraphs.add(String.format("填充分段%02d。", index));
    }
    PreviewBook book = new PreviewBook(
        "我的一生",
        "口述回忆录",
        null,
        List.of(
            new PreviewChapter("童年", "童年", List.of(
                new PreviewStory("很长的讲述", paragraphs, 0)))));

    PreviewResult result = new PdfBoxPreviewRenderer().render(book);

    try (PDDocument document = Loader.loadPDF(result.pdf())) {
      List<PositionedLine> lines = captureLines(document);
      List<PositionedLine> bodyLines =
          lines.stream().filter(line -> line.text().startsWith("填充分段")).toList();
      assertThat(bodyLines).hasSize(70);

      Map<Integer, List<PositionedLine>> byPage = new LinkedHashMap<>();
      for (PositionedLine line : bodyLines) {
        byPage.computeIfAbsent(line.page(), ignored -> new ArrayList<>()).add(line);
      }
      assertThat(byPage.size()).isGreaterThanOrEqualTo(3);
      int firstBodyPage = bodyLines.get(0).page();
      float topBaseline = 20f * (72f / 25.4f) + 17f;
      for (Map.Entry<Integer, List<PositionedLine>> entry : byPage.entrySet()) {
        assertThat(entry.getValue().size()).isGreaterThan(1);
        if (entry.getKey() == firstBodyPage) {
          continue;
        }
        PositionedLine firstOnPage = entry.getValue().get(0);
        assertThat(firstOnPage.y())
            .as("first paragraph line on page %s", entry.getKey())
            .isCloseTo(topBaseline, within(0.75f));
      }
    }
  }

  @Test
  void paragraphWhoseLastLineBreaksPageDoesNotAddGapAtNewPageTop() throws IOException {
    List<String> logicalLines = new ArrayList<>();
    for (int index = 1; index <= 30; index++) {
      logicalLines.add(String.format("长段第%02d行", index));
    }
    PreviewBook book = new PreviewBook(
        "我的一生",
        "口述回忆录",
        null,
        List.of(
            new PreviewChapter("童年", "童年", List.of(
                new PreviewStory(
                    "很长的讲述",
                    List.of(String.join("\n", logicalLines), "下一段第一行。"),
                    0)))));

    PreviewResult result = new PdfBoxPreviewRenderer().render(book);

    try (PDDocument document = Loader.loadPDF(result.pdf())) {
      List<PositionedLine> lines = captureLines(document);
      PositionedLine line29 = lineContaining(lines, "长段第29行");
      PositionedLine line30 = lineContaining(lines, "长段第30行");
      PositionedLine nextParagraph = lineContaining(lines, "下一段第一行。");
      float topBaseline = 20f * (72f / 25.4f) + 17f;

      assertThat(line29.page()).isEqualTo(nextParagraph.page() - 1);
      assertThat(line30.page()).isEqualTo(nextParagraph.page());
      assertThat(line30.y()).isCloseTo(topBaseline, within(0.75f));
      assertThat(nextParagraph.y() - line30.y()).isCloseTo(17f, within(0.5f));
    }
  }

  private static PositionedLine lineContaining(List<PositionedLine> lines, String marker) {
    return lines.stream()
        .filter(line -> line.text().equals(marker))
        .findFirst()
        .orElseThrow(() -> new AssertionError("missing rendered line: " + marker + " in " + lines));
  }

  private static List<PositionedLine> captureLines(PDDocument document) throws IOException {
    PositionCapturingStripper stripper = new PositionCapturingStripper();
    stripper.getText(document);
    return stripper.lines;
  }

  private record PositionedLine(String text, float y, int page) {}

  private static final class PositionCapturingStripper extends PDFTextStripper {
    private final List<PositionedLine> lines = new ArrayList<>();

    @Override
    protected void writeString(String text, List<TextPosition> textPositions) throws IOException {
      String cleaned = text == null ? "" : text.strip();
      if (!cleaned.isEmpty() && !textPositions.isEmpty()) {
        lines.add(new PositionedLine(cleaned, textPositions.get(0).getYDirAdj(), getCurrentPageNo()));
      }
      super.writeString(text, textPositions);
    }
  }
}
