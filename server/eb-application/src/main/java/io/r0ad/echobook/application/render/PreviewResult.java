package io.r0ad.echobook.application.render;

/** 渲染结果：PDF 字节 + 页数。 */
public record PreviewResult(byte[] pdf, int pages) {

  public PreviewResult {
    if (pdf == null || pdf.length == 0) {
      throw new IllegalArgumentException("pdf required");
    }
    if (pages < 1) {
      throw new IllegalArgumentException("pages must be >= 1");
    }
    pdf = pdf.clone();
  }

  @Override
  public byte[] pdf() {
    return pdf.clone();
  }
}
