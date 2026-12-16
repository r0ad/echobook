package io.r0ad.echobook.infrastructure.storage;

import static org.assertj.core.api.Assertions.assertThat;

import java.nio.file.Path;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class LocalAssetStorageTest {

  @TempDir Path uploadRoot;

  @Test
  void deleteRemovesStoredPhotoAndIsIdempotent() {
    LocalAssetStorage storage = new LocalAssetStorage(uploadRoot.toString());
    String key = storage.store("book-1", "asset-1", "jpg", new byte[] {1, 2, 3});
    assertThat(storage.exists(key)).isTrue();

    storage.delete(key);
    storage.delete(key);

    assertThat(storage.exists(key)).isFalse();
    assertThat(storage.load(key)).isNull();
  }
}
