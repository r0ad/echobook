package io.r0ad.echobook.domain.asset;

public interface AssetStorage {

  /**
   * 保存文件内容，返回可用于后续读取的 storageKey。
   */
  String store(String bookId, String assetId, String extension, byte[] content);

  byte[] load(String storageKey);

  boolean exists(String storageKey);

  default void delete(String storageKey) {
    throw new UnsupportedOperationException("delete");
  }
}
