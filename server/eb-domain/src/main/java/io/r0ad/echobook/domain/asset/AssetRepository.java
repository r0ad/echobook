package io.r0ad.echobook.domain.asset;

import java.util.List;
import java.util.Optional;

public interface AssetRepository {

  void save(Asset asset);

  default void save(Asset asset, String idempotencyKey) {
    save(asset);
  }

  default Optional<Asset> findByIdempotencyKey(
      String bookId, String uploaderId, String idempotencyKey) {
    return Optional.empty();
  }

  Optional<Asset> findById(String assetId);

  List<Asset> findByBookId(String bookId);
}
