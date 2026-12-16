package io.r0ad.echobook.infrastructure.storage;

import io.r0ad.echobook.domain.asset.AssetStorage;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

@Component
public class LocalAssetStorage implements AssetStorage {

  private final Path root;

  public LocalAssetStorage(@Value("${echobook.storage.local-root:./data/uploads}") String root) {
    this.root = Path.of(root).toAbsolutePath().normalize();
  }

  @Override
  public String store(String bookId, String assetId, String extension, byte[] content) {
    String key = bookId + "/" + assetId + "." + extension;
    Path target = resolve(key);
    try {
      Files.createDirectories(target.getParent());
      Path temp = Files.createTempFile(target.getParent(), "upload-", ".tmp");
      Files.write(temp, content);
      Files.move(temp, target, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
      return key;
    } catch (IOException e) {
      throw new UncheckedIOException("写入文件失败", e);
    }
  }

  @Override
  public byte[] load(String storageKey) {
    Path target = resolve(storageKey);
    try {
      return Files.readAllBytes(target);
    } catch (IOException e) {
      return null;
    }
  }

  @Override
  public boolean exists(String storageKey) {
    return Files.exists(resolve(storageKey));
  }

  @Override
  public void delete(String storageKey) {
    Path target = resolve(storageKey);
    try {
      Files.deleteIfExists(target);
    } catch (IOException e) {
      throw new UncheckedIOException("删除文件失败", e);
    }
  }

  private Path resolve(String key) {
    Path target = root.resolve(key).normalize();
    if (!target.startsWith(root)) {
      throw new IllegalArgumentException("非法存储路径");
    }
    return target;
  }

  public Path root() {
    return root;
  }
}
