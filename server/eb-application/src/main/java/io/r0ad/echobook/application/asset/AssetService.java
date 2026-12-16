package io.r0ad.echobook.application.asset;

import io.r0ad.echobook.application.book.BookService;
import io.r0ad.echobook.common.BusinessException;
import io.r0ad.echobook.common.ErrorCode;
import io.r0ad.echobook.domain.asset.Asset;
import io.r0ad.echobook.domain.asset.AssetRepository;
import io.r0ad.echobook.domain.asset.AssetStorage;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Clock;
import java.time.Instant;
import java.util.HexFormat;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.UUID;
import javax.imageio.ImageIO;

public class AssetService {

  public static final int MAX_BYTES = 10 * 1024 * 1024;
  private static final Set<String> ALLOWED_MIME = Set.of("image/jpeg", "image/png");

  private final AssetRepository assets;
  private final BookService books;
  private final AssetStorage storage;
  private final Clock clock;

  public AssetService(AssetRepository assets, BookService books, AssetStorage storage, Clock clock) {
    this.assets = assets;
    this.books = books;
    this.storage = storage;
    this.clock = clock;
  }

  public Asset upload(String bookId, String userId, String filename, String mime, byte[] content) {
    return upload(bookId, userId, filename, mime, content, null);
  }

  public Asset upload(
      String bookId, String userId, String filename, String mime, byte[] content,
      String idempotencyKey) {
    books.requireWriter(bookId, userId);
    String key = idempotencyKey == null || idempotencyKey.isBlank()
        ? null : idempotencyKey.strip();
    if (key != null && key.length() > 100) {
      throw new BusinessException(ErrorCode.VALIDATION_FAILED, "Idempotency-Key 最多 100 个字符");
    }
    if (key != null) {
      var existing = assets.findByIdempotencyKey(bookId, userId, key);
      if (existing.isPresent()) {
        return existing.get();
      }
    }
    if (content == null || content.length == 0) {
      throw new BusinessException(ErrorCode.VALIDATION_FAILED, "文件为空");
    }
    if (content.length > MAX_BYTES) {
      throw new BusinessException(ErrorCode.PAYLOAD_TOO_LARGE);
    }
    String normalizedMime = normalizeMime(mime);
    if (!ALLOWED_MIME.contains(normalizedMime)) {
      throw new BusinessException(ErrorCode.UNSUPPORTED_MEDIA);
    }

    BufferedImage image;
    try {
      image = ImageIO.read(new ByteArrayInputStream(content));
    } catch (IOException e) {
      throw new BusinessException(ErrorCode.UNSUPPORTED_MEDIA);
    }
    if (image == null) {
      throw new BusinessException(ErrorCode.UNSUPPORTED_MEDIA, "文件不是可识别的图片");
    }

    String assetId = UUID.randomUUID().toString();
    String extension = normalizedMime.equals("image/png") ? "png" : "jpg";
    String storageKey = storage.store(bookId, assetId, extension, content);

    Instant now = clock.instant();
    Asset asset = new Asset(
        assetId,
        bookId,
        userId,
        safeFilename(filename),
        normalizedMime,
        content.length,
        sha256(content),
        image.getWidth(),
        image.getHeight(),
        storageKey,
        now);
    assets.save(asset, key);
    return asset;
  }

  public Asset getForMember(String assetId, String userId) {
    Asset asset = assets.findById(assetId)
        .orElseThrow(() -> new BusinessException(ErrorCode.NOT_FOUND, "照片不存在"));
    books.requireMember(asset.bookId(), userId);
    return asset;
  }

  public List<Asset> listForMember(String bookId, String userId) {
    books.requireMember(bookId, userId);
    return assets.findByBookId(bookId);
  }

  public byte[] content(String assetId, String userId) {
    Asset asset = getForMember(assetId, userId);
    byte[] content = storage.load(asset.storageKey());
    if (content == null) {
      throw new BusinessException(ErrorCode.NOT_FOUND, "照片文件不存在");
    }
    return content;
  }

  private static String normalizeMime(String mime) {
    if (mime == null) {
      return "";
    }
    int semicolon = mime.indexOf(';');
    String value = semicolon >= 0 ? mime.substring(0, semicolon) : mime;
    return value.strip().toLowerCase(Locale.ROOT);
  }

  private static String safeFilename(String filename) {
    if (filename == null || filename.isBlank()) {
      return "photo";
    }
    String name = filename.replace('\\', '/');
    int slash = name.lastIndexOf('/');
    return slash >= 0 ? name.substring(slash + 1) : name;
  }

  private static String sha256(byte[] content) {
    try {
      return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(content));
    } catch (NoSuchAlgorithmException e) {
      throw new IllegalStateException("SHA-256 不可用", e);
    }
  }
}
