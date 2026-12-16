package io.r0ad.echobook.application.book;

import io.r0ad.echobook.application.asset.AssetService;
import io.r0ad.echobook.domain.asset.Asset;
import io.r0ad.echobook.domain.asset.AssetStorage;
import io.r0ad.echobook.domain.book.Book;
import io.r0ad.echobook.domain.draft.DraftWithParagraphs;
import io.r0ad.echobook.domain.memory.Memory;
import io.r0ad.echobook.domain.outline.Outline;
import io.r0ad.echobook.domain.story.Story;
import java.io.IOException;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Instant;
import java.util.ArrayList;
import java.util.HexFormat;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.regex.Pattern;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

/**
 * 把成员可读的书籍档案与照片原件写成一个可下载的 ZIP 容器。
 *
 * <p>清单只记录安全资产名与包内路径；用户提供的文件名仅作为 JSON 文本。照片逐张校验并写入，
 * 不把全书照片同时读入内存。
 */
public class BookArchiveService {
  private static final Pattern SAFE_ID = Pattern.compile("[A-Za-z0-9_-]{1,80}");

  private final BookExportService exports;
  private final AssetService assets;
  private final AssetStorage storage;

  public BookArchiveService(
      BookExportService exports, AssetService assets, AssetStorage storage) {
    this.exports = exports;
    this.assets = assets;
    this.storage = storage;
  }

  /** 完成鉴权、数据读取与路径生成；此阶段失败仍可由 HTTP 层返回正常错误响应。 */
  public PreparedArchive prepare(String bookId, String userId) {
    BookExport source = exports.export(bookId, userId);
    List<Asset> storedAssets = assets.listForMember(bookId, userId);
    List<ArchivedAsset> metadata = new ArrayList<>(storedAssets.size());
    List<ArchivedBlob> blobs = new ArrayList<>(storedAssets.size());
    for (Asset asset : storedAssets) {
      String extension = extensionFor(asset.mime());
      String safeId = safeId(asset.id());
      String path = "photos/" + safeId + "." + extension;
      metadata.add(
          new ArchivedAsset(
              asset.id(),
              asset.filename(),
              asset.mime(),
              asset.sizeBytes(),
              asset.sha256(),
              asset.width(),
              asset.height(),
              asset.createdAt(),
              path));
      blobs.add(
          new ArchivedBlob(
              path, asset.storageKey(), asset.sizeBytes(), asset.sha256()));
    }
    ArchiveManifest manifest =
        new ArchiveManifest(
            2,
            source.exportedAt(),
            source.book(),
            source.stories(),
            source.memories(),
            source.latestOutline(),
            source.draftsByStory(),
            metadata);
    return new PreparedArchive(manifest, blobs);
  }

  /**
   * 写入完整 ZIP。只有清单与全部照片均校验通过才写入中央目录；失败时中止流，避免生成看似完整的残缺包。
   */
  public void write(PreparedArchive prepared, byte[] manifestJson, OutputStream output)
      throws IOException {
    AbortableZipOutputStream zip = new AbortableZipOutputStream(output);
    boolean complete = false;
    try {
      zip.putNextEntry(new ZipEntry("archive.json"));
      zip.write(manifestJson);
      zip.closeEntry();
      for (ArchivedBlob blob : prepared.blobs()) {
        byte[] content = storage.load(blob.storageKey());
        if (content == null) {
          throw new IOException("档案包照片缺失");
        }
        if (content.length != blob.sizeBytes()
            || !blob.sha256().equalsIgnoreCase(sha256(content))) {
          throw new IOException("档案包照片校验失败");
        }
        zip.putNextEntry(new ZipEntry(blob.path()));
        zip.write(content);
        zip.closeEntry();
      }
      zip.complete();
      complete = true;
    } finally {
      if (!complete) {
        zip.abort();
      }
    }
  }

  public record ArchiveManifest(
      int formatVersion,
      Instant exportedAt,
      Book book,
      List<Story> stories,
      List<Memory> memories,
      Outline latestOutline,
      Map<String, List<DraftWithParagraphs>> draftsByStory,
      List<ArchivedAsset> assets) {
    public ArchiveManifest {
      stories = List.copyOf(stories);
      memories = List.copyOf(memories);
      draftsByStory = Map.copyOf(draftsByStory);
      assets = List.copyOf(assets);
    }
  }

  /** 可公开的资产描述；不包含存储键、上传者或服务器路径。 */
  public record ArchivedAsset(
      String id,
      String filename,
      String mime,
      long sizeBytes,
      String sha256,
      Integer width,
      Integer height,
      Instant createdAt,
      String path) {}

  private record ArchivedBlob(String path, String storageKey, long sizeBytes, String sha256) {}

  public static final class PreparedArchive {
    private final ArchiveManifest manifest;
    private final List<ArchivedBlob> blobs;

    private PreparedArchive(ArchiveManifest manifest, List<ArchivedBlob> blobs) {
      this.manifest = manifest;
      this.blobs = List.copyOf(blobs);
    }

    public ArchiveManifest manifest() {
      return manifest;
    }

    private List<ArchivedBlob> blobs() {
      return blobs;
    }
  }

  private static String safeId(String assetId) {
    if (assetId != null && SAFE_ID.matcher(assetId).matches()) {
      return assetId;
    }
    String source = assetId == null ? "unknown" : assetId;
    return UUID.nameUUIDFromBytes(source.getBytes(StandardCharsets.UTF_8)).toString();
  }

  private static String extensionFor(String mime) {
    if ("image/png".equals(mime)) {
      return "png";
    }
    if ("image/jpeg".equals(mime)) {
      return "jpg";
    }
    throw new IllegalStateException("照片格式不允许归档");
  }

  private static String sha256(byte[] content) {
    try {
      return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(content));
    } catch (NoSuchAlgorithmException e) {
      throw new IllegalStateException("SHA-256 不可用", e);
    }
  }

  /** 失败时释放压缩器但不写中央目录，使输出不是合法 ZIP。 */
  private static final class AbortableZipOutputStream extends ZipOutputStream {
    private boolean closed;

    private AbortableZipOutputStream(OutputStream output) {
      super(output, StandardCharsets.UTF_8);
    }

    private void complete() throws IOException {
      finish();
      closed = true;
      super.close();
    }

    private void abort() throws IOException {
      if (!closed) {
        closed = true;
        def.end();
        out.close();
      }
    }
  }
}
