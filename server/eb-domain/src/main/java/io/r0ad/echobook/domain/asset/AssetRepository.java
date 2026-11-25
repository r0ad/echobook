package io.r0ad.echobook.domain.asset;

import java.util.Optional;

public interface AssetRepository {

  void save(Asset asset);

  Optional<Asset> findById(String assetId);
}
