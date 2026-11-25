package io.r0ad.echobook.application.render;

/** 预览渲染端口：application 不依赖具体 PDF 库。 */
public interface PreviewRenderer {

  PreviewResult render(PreviewBook book);
}
