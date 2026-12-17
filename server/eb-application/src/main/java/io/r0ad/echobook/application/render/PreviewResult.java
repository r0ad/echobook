package io.r0ad.echobook.application.render;

/** 渲染结果：PDF 字节、页数，以及放入只读虚拟章的未编排讲述数。 */
public record PreviewResult(byte[] pdf, int pages, int unoutlinedStories) {

  public PreviewResult(byte[] pdf, int pages) {
    this(pdf, pages, 0);
  }

  public PreviewResult {
    if (pdf == null || pdf.length == 0) {
      throw new IllegalArgumentException("pdf required");
    }
    if (pages < 1) {
      throw new IllegalArgumentException("pages must be >= 1");
    }
    if (unoutlinedStories < 0) {
      throw new IllegalArgumentException("unoutlinedStories must be >= 0");
    }
    pdf = pdf.clone();
  }

  @Override
  public byte[] pdf() {
    return pdf.clone();
  }
}
