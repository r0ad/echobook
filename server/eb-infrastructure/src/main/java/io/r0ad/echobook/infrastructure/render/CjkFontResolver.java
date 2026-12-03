package io.r0ad.echobook.infrastructure.render;

import io.r0ad.echobook.common.BusinessException;
import io.r0ad.echobook.common.ErrorCode;
import java.io.Closeable;
import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import org.apache.fontbox.ttf.OpenTypeFont;
import org.apache.fontbox.ttf.TrueTypeCollection;
import org.apache.fontbox.ttf.TrueTypeFont;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.font.PDType0Font;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/** 解析可用的中文 TTF/TTC 字体；找不到时明确失败，绝不输出乱码。 */
public class CjkFontResolver {

  private static final Logger log = LoggerFactory.getLogger(CjkFontResolver.class);

  private static final List<String> CANDIDATES = List.of(
      "C:/Windows/Fonts/simhei.ttf",
      "C:/Windows/Fonts/msyh.ttc",
      "C:/Windows/Fonts/simsun.ttc",
      "/usr/share/fonts/truetype/noto/NotoSansCJK-Regular.ttf",
      "/usr/share/fonts/opentype/noto/NotoSansCJK-Regular.ttc",
      "/usr/share/fonts/truetype/wqy/wqy-microhei.ttc",
      "/usr/share/fonts/truetype/arphic/uming.ttc",
      "/System/Library/Fonts/PingFang.ttc");

  public FontHolder load(PDDocument document) throws IOException {
    List<Path> paths = locateAll();
    for (Path path : paths) {
      try {
        return loadFrom(document, path);
      } catch (IOException | RuntimeException e) {
        log.warn("跳过不可嵌入的中文字体 {}：{}", path, e.getMessage());
      }
    }
    throw new BusinessException(
        ErrorCode.SERVICE_UNAVAILABLE_FONT,
        "预览需要可嵌入的中文字体：请安装 fonts-wqy-microhei（TrueType），或设置 ECHOBOOK_RENDER_FONT_PATH 指向 TTF/TTC 文件");
  }

  private FontHolder loadFrom(PDDocument document, Path path) throws IOException {
    String name = path.getFileName().toString().toLowerCase(java.util.Locale.ROOT);
    if (name.endsWith(".ttc")) {
      TrueTypeCollection collection = new TrueTypeCollection(path.toFile());
      List<TrueTypeFont> fonts = new ArrayList<>();
      collection.processAllFonts(fonts::add);
      for (TrueTypeFont font : fonts) {
        try {
          // OpenType/CFF 字体没有 glyf 表，PDFBox 无法嵌入；跳过该字面。
          boolean subset = !(font instanceof OpenTypeFont openType && openType.isPostScript());
          PDType0Font loaded = PDType0Font.load(document, font, subset);
          return new FontHolder(loaded, collection);
        } catch (IOException | RuntimeException ignored) {
          // 尝试字体集合里的下一个字面
        }
      }
      collection.close();
      throw new IOException("字体集合中没有可嵌入的字面");
    }
    InputStream input = Files.newInputStream(path);
    try {
      boolean subset = !name.endsWith(".otf");
      return new FontHolder(PDType0Font.load(document, input, subset), input);
    } catch (IOException e) {
      input.close();
      throw e;
    }
  }

  private List<Path> locateAll() {
    List<String> candidates = new ArrayList<>();
    String property = System.getProperty("echobook.render.font-path");
    if (property != null && !property.isBlank()) {
      candidates.add(property);
    }
    String env = System.getenv("ECHOBOOK_RENDER_FONT_PATH");
    if (env != null && !env.isBlank()) {
      candidates.add(env);
    }
    candidates.addAll(CANDIDATES);
    List<Path> found = new ArrayList<>();
    for (String candidate : candidates) {
      Path path = Path.of(candidate);
      if (Files.isRegularFile(path)) {
        found.add(path);
      }
    }
    return found;
  }

  /** 字体与需要保持打开的字体集。 */
  public static final class FontHolder implements AutoCloseable {
    private final PDType0Font font;
    private final Closeable collection;

    FontHolder(PDType0Font font, Closeable collection) {
      this.font = font;
      this.collection = collection;
    }

    public PDType0Font font() {
      return font;
    }

    @Override
    public void close() throws IOException {
      if (collection != null) {
        collection.close();
      }
    }
  }

  /** 便于测试注入：直接指定一个字体文件。 */
  static boolean exists(String path) {
    return path != null && new File(path).isFile();
  }
}
