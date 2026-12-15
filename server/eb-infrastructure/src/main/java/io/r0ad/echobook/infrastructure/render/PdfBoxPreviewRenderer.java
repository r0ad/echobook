package io.r0ad.echobook.infrastructure.render;

import io.r0ad.echobook.application.render.PreviewBook;
import io.r0ad.echobook.application.render.PreviewChapter;
import io.r0ad.echobook.application.render.PreviewRenderer;
import io.r0ad.echobook.application.render.PreviewResult;
import io.r0ad.echobook.application.render.PreviewStory;
import io.r0ad.echobook.common.BusinessException;
import io.r0ad.echobook.common.ErrorCode;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.util.List;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.PDPage;
import org.apache.pdfbox.pdmodel.PDPageContentStream;
import org.apache.pdfbox.pdmodel.common.PDRectangle;
import org.apache.pdfbox.pdmodel.font.PDType0Font;

/**
 * PDFBox 预览渲染器：封面 → 目录 → 各章正文（170×240mm，正文 10.5/17pt）。
 * 先生成一次测量章节起始页，再正式输出带页码的目录。
 */
public class PdfBoxPreviewRenderer implements PreviewRenderer {

  private static final float MM = 72f / 25.4f;
  private static final float PAGE_W = 170 * MM;
  private static final float PAGE_H = 240 * MM;
  private static final float MARGIN_TOP = 20 * MM;
  private static final float MARGIN_BOTTOM = 22 * MM;
  private static final float MARGIN_LEFT = 22 * MM;
  private static final float MARGIN_RIGHT = 18 * MM;
  private static final float CONTENT_W = PAGE_W - MARGIN_LEFT - MARGIN_RIGHT;
  private static final float BODY_SIZE = 10.5f;
  private static final float BODY_LEADING = 17f;
  private static final float PARAGRAPH_GAP = 8f;

  private final CjkFontResolver fontResolver;

  public PdfBoxPreviewRenderer() {
    this(new CjkFontResolver());
  }

  public PdfBoxPreviewRenderer(CjkFontResolver fontResolver) {
    this.fontResolver = fontResolver;
  }

  @Override
  public PreviewResult render(PreviewBook book) {
    try {
      int[] starts = measureChapterStarts(book);
      return write(book, starts);
    } catch (BusinessException e) {
      throw e;
    } catch (IOException e) {
      throw new BusinessException(ErrorCode.SERVICE_UNAVAILABLE, "预览渲染失败：" + e.getMessage());
    }
  }

  /** 第一遍：只写封面与章节，记录每章起始页（不含目录页）。 */
  private int[] measureChapterStarts(PreviewBook book) throws IOException {
    try (PDDocument document = new PDDocument()) {
      CjkFontResolver.FontHolder holder = fontResolver.load(document);
      try {
        Layout layout = new Layout(document, holder.font());
        layout.cover(book);
        int[] starts = new int[book.chapters().size()];
        for (int i = 0; i < book.chapters().size(); i++) {
          starts[i] = layout.chapter(book.chapters().get(i));
        }
        layout.close();
        return starts;
      } finally {
        holder.close();
      }
    }
  }

  /** 第二遍：正式输出，目录页码 = 测量页 + 1（插入目录页后正文整体后移一页）。 */
  private PreviewResult write(PreviewBook book, int[] starts) throws IOException {
    try (PDDocument document = new PDDocument()) {
      CjkFontResolver.FontHolder holder = fontResolver.load(document);
      try {
        Layout layout = new Layout(document, holder.font());
        layout.cover(book);
        layout.tableOfContents(book, starts);
        for (PreviewChapter chapter : book.chapters()) {
          layout.chapter(chapter);
        }
        layout.close();
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        document.save(out);
        return new PreviewResult(out.toByteArray(), document.getNumberOfPages());
      } finally {
        holder.close();
      }
    }
  }

  private static final class Layout implements AutoCloseable {

    private final PDDocument document;
    private final PDType0Font font;
    private PDPageContentStream stream;
    private float y;

    Layout(PDDocument document, PDType0Font font) {
      this.document = document;
      this.font = font;
    }

    int cover(PreviewBook book) throws IOException {
      newPage();
      y -= 120;
      writeParagraph(book.title(), 26, 34, true);
      if (book.subtitle() != null) {
        y -= 18;
        writeParagraph(book.subtitle(), 14, 22, true);
      }
      if (book.dedication() != null) {
        y -= 26;
        writeParagraph(book.dedication(), 11, 18, true);
      }
      drawLine("预览版", 9, MARGIN_BOTTOM + 6);
      return 1;
    }

    void tableOfContents(PreviewBook book, int[] starts) throws IOException {
      newPage();
      writeParagraph("目录", 18, 26, false);
      y -= 10;
      List<PreviewChapter> chapters = book.chapters();
      for (int i = 0; i < chapters.size(); i++) {
        PreviewChapter chapter = chapters.get(i);
        int page = starts[i] + 1;
        String entry = chapter.themeLabel() + " · " + chapter.title();
        String line = entry;
        float entryWidth = textWidth(line, 10.5f) + textWidth("  " + page, 10.5f);
        if (entryWidth > CONTENT_W) {
          line = entry.substring(0, Math.min(entry.length(), 18)) + "…";
        }
        writeParagraph(line + "    " + page, 10.5f, 22, false);
      }
    }

    int chapter(PreviewChapter chapter) throws IOException {
      newPage();
      int startPage = document.getNumberOfPages();
      writeParagraph(chapter.themeLabel(), 9, 13, false);
      y -= 2;
      writeParagraph(chapter.title(), 16, 24, false);
      y -= 6;
      for (PreviewStory story : chapter.stories()) {
        if (y - 40 < MARGIN_BOTTOM + BODY_LEADING) {
          newPage();
        }
        writeParagraph(story.title(), 12, 18, false);
        y -= 2;
        writeParagraphs(story.paragraphs(), BODY_SIZE, BODY_LEADING);
        y -= 14;
      }
      return startPage;
    }

    private void writeParagraphs(List<String> paragraphs, float size, float leading)
        throws IOException {
      for (int index = 0; index < paragraphs.size(); index++) {
        boolean brokeOnLastLine =
            writeParagraph(paragraphs.get(index), size, leading, false);
        if (index < paragraphs.size() - 1 && !brokeOnLastLine) {
          addParagraphGap();
        }
      }
    }

    private void addParagraphGap() {
      if (y > MARGIN_BOTTOM) {
        y -= PARAGRAPH_GAP;
      }
    }

    /**
     * 写入一个段落并返回「最后一行是否恰好触发换页」。段内逻辑换行保留为正常行距，
     * 段间距只由 {@link #writeParagraphs} 在段落之间追加。
     */
    private boolean writeParagraph(String text, float size, float leading, boolean centered)
        throws IOException {
      String[] logicalLines = (text == null ? "" : text).split("\\r\\n|\\r|\\n", -1);
      boolean lastLineBrokePage = false;
      for (String logicalLine : logicalLines) {
        for (String line : wrap(logicalLine, size)) {
          lastLineBrokePage = false;
          if (y - leading < MARGIN_BOTTOM) {
            newPage();
            lastLineBrokePage = true;
          }
          y -= leading;
          if (line.isEmpty()) {
            continue;
          }
          float x = centered ? (PAGE_W - textWidth(line, size)) / 2 : MARGIN_LEFT;
          drawText(line, size, x);
        }
      }
      return lastLineBrokePage;
    }

    private void drawText(String line, float size, float x) throws IOException {
      stream.beginText();
      stream.setFont(font, size);
      stream.newLineAtOffset(x, y);
      stream.showText(line);
      stream.endText();
    }

    private List<String> wrap(String text, float size) throws IOException {
      String normalized = text == null ? "" : text.strip();
      if (normalized.isEmpty()) {
        return List.of("");
      }
      java.util.List<String> lines = new java.util.ArrayList<>();
      StringBuilder current = new StringBuilder();
      for (int i = 0; i < normalized.length(); i++) {
        char c = normalized.charAt(i);
        String candidate = current.toString() + c;
        if (textWidth(candidate, size) > CONTENT_W && current.length() > 0) {
          lines.add(current.toString());
          current.setLength(0);
          if (c != ' ') {
            current.append(c);
          }
        } else {
          current.append(c);
        }
      }
      if (current.length() > 0) {
        lines.add(current.toString());
      }
      return lines;
    }

    private float textWidth(String text, float size) throws IOException {
      return font.getStringWidth(text) / 1000f * size;
    }

    private void drawLine(String text, float size, float atY) throws IOException {
      stream.beginText();
      stream.setFont(font, size);
      stream.newLineAtOffset(MARGIN_LEFT, atY);
      stream.showText(text);
      stream.endText();
    }

    private void newPage() throws IOException {
      closeStream();
      PDPage page = new PDPage(new PDRectangle(PAGE_W, PAGE_H));
      document.addPage(page);
      stream = new PDPageContentStream(document, page);
      y = PAGE_H - MARGIN_TOP;
    }

    private void closeStream() throws IOException {
      if (stream != null) {
        stream.close();
        stream = null;
      }
    }

    @Override
    public void close() throws IOException {
      closeStream();
    }
  }
}
