package io.r0ad.echobook.domain.asset;

import java.time.Instant;
import java.util.Objects;

public record Asset(
    String id,
    String bookId,
    String uploaderId,
    String filename,
    String mime,
    long sizeBytes,
    String sha256,
    Integer width,
    Integer height,
    String storageKey,
    Instant createdAt) {

  public Asset {
    Objects.requireNonNull(id, "id");
    Objects.requireNonNull(bookId, "bookId");
    Objects.requireNonNull(uploaderId, "uploaderId");
    Objects.requireNonNull(filename, "filename");
    Objects.requireNonNull(mime, "mime");
    Objects.requireNonNull(storageKey, "storageKey");
    Objects.requireNonNull(createdAt, "createdAt");
    if (sizeBytes <= 0) {
      throw new IllegalArgumentException("文件大小必须大于 0");
    }
  }
}
