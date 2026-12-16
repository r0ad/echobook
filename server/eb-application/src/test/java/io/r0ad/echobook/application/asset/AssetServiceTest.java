package io.r0ad.echobook.application.asset;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import io.r0ad.echobook.application.book.BookService;
import io.r0ad.echobook.application.book.InMemoryBookRepository;
import io.r0ad.echobook.common.BusinessException;
import io.r0ad.echobook.common.ErrorCode;
import io.r0ad.echobook.domain.asset.Asset;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import javax.imageio.ImageIO;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class AssetServiceTest {

  private InMemoryAssetRepository assets;
  private InMemoryAssetStorage storage;
  private AssetService service;
  private InMemoryBookRepository books;
  private String bookId;

  @BeforeEach
  void setUp() {
    books = new InMemoryBookRepository();
    assets = new InMemoryAssetRepository();
    storage = new InMemoryAssetStorage();
    service = new AssetService(
        assets, new BookService(books, InMemoryBookRepository.fixedClock()), storage,
        InMemoryBookRepository.fixedClock());
    bookId = books.seed("给妈妈的书", "u1").id();
  }

  @Test
  void uploadsPngAndRecordsMetadata() throws Exception {
    Asset asset = service.upload(bookId, "u1", "ma.png", "image/png", png(2, 3));

    assertThat(asset.mime()).isEqualTo("image/png");
    assertThat(asset.sizeBytes()).isEqualTo(png(2, 3).length);
    assertThat(asset.width()).isEqualTo(2);
    assertThat(asset.height()).isEqualTo(3);
    assertThat(asset.sha256()).hasSize(64);
    assertThat(storage.load(asset.storageKey())).isNotEmpty();
  }

  @Test
  void rejectsOversizedFile() {
    byte[] tooLarge = new byte[AssetService.MAX_BYTES + 1];

    assertThatThrownBy(() -> service.upload(bookId, "u1", "big.png", "image/png", tooLarge))
        .isInstanceOf(BusinessException.class)
        .extracting(e -> ((BusinessException) e).errorCode())
        .isEqualTo(ErrorCode.PAYLOAD_TOO_LARGE);
  }

  @Test
  void repeatedPhotoIdempotencyKeyReturnsOriginalUpload() throws Exception {
    byte[] image = png(1, 1);
    Asset first = service.upload(bookId, "u1", "a.png", "image/png", image, "photo-retry-1");
    Asset second = service.upload(bookId, "u1", "a.png", "image/png", image, "photo-retry-1");

    assertThat(second.id()).isEqualTo(first.id());
    assertThat(service.listForMember(bookId, "u1")).hasSize(1);
  }

  @Test
  void rejectsUnsupportedMedia() {
    assertThatThrownBy(() -> service.upload(bookId, "u1", "a.txt", "text/plain", "hello".getBytes()))
        .isInstanceOf(BusinessException.class)
        .extracting(e -> ((BusinessException) e).errorCode())
        .isEqualTo(ErrorCode.UNSUPPORTED_MEDIA);
  }

  @Test
  void rejectsNonMember() throws Exception {
    assertThatThrownBy(() -> service.upload(bookId, "u2", "ma.png", "image/png", png(1, 1)))
        .isInstanceOf(BusinessException.class)
        .extracting(e -> ((BusinessException) e).errorCode())
        .isEqualTo(ErrorCode.NOT_FOUND);
  }

  @Test
  void memberCanReadContent() throws Exception {
    Asset asset = service.upload(bookId, "u1", "ma.png", "image/png", png(1, 1));

    assertThat(service.content(asset.id(), "u1")).isNotEmpty();
    assertThatThrownBy(() -> service.content(asset.id(), "u2"))
        .isInstanceOf(BusinessException.class)
        .extracting(e -> ((BusinessException) e).errorCode())
        .isEqualTo(ErrorCode.NOT_FOUND);
  }

  @Test
  void listsOnlyCurrentBookAssetsForMember() throws Exception {
    Asset first = service.upload(bookId, "u1", "first.png", "image/png", png(1, 1));
    Asset second = service.upload(bookId, "u1", "second.png", "image/png", png(2, 2));
    String otherBookId = books.seed("另一本书", "u1").id();
    service.upload(otherBookId, "u1", "other.png", "image/png", png(1, 1));

    assertThat(service.listForMember(bookId, "u1"))
        .extracting(Asset::id)
        .containsExactlyInAnyOrder(first.id(), second.id());
  }

  @Test
  void rejectsListingForNonMemberOrUnknownBook() throws Exception {
    service.upload(bookId, "u1", "first.png", "image/png", png(1, 1));

    assertThatThrownBy(() -> service.listForMember(bookId, "u2"))
        .isInstanceOf(BusinessException.class)
        .extracting(e -> ((BusinessException) e).errorCode())
        .isEqualTo(ErrorCode.NOT_FOUND);
    assertThatThrownBy(() -> service.listForMember("missing-book", "u1"))
        .isInstanceOf(BusinessException.class)
        .extracting(e -> ((BusinessException) e).errorCode())
        .isEqualTo(ErrorCode.NOT_FOUND);
  }

  private static byte[] png(int width, int height) throws Exception {
    BufferedImage image = new BufferedImage(width, height, BufferedImage.TYPE_INT_RGB);
    ByteArrayOutputStream out = new ByteArrayOutputStream();
    ImageIO.write(image, "png", out);
    return out.toByteArray();
  }

  static class InMemoryAssetRepository implements io.r0ad.echobook.domain.asset.AssetRepository {
    private final Map<String, Asset> assets = new HashMap<>();
    private final Map<String, Asset> byKey = new HashMap<>();

    @Override
    public void save(Asset asset) {
      assets.put(asset.id(), asset);
    }

    @Override
    public void save(Asset asset, String idempotencyKey) {
      save(asset);
      if (idempotencyKey != null) {
        byKey.put(asset.bookId() + "|" + asset.uploaderId() + "|" + idempotencyKey, asset);
      }
    }

    @Override
    public Optional<Asset> findByIdempotencyKey(
        String bookId, String uploaderId, String idempotencyKey) {
      return Optional.ofNullable(byKey.get(bookId + "|" + uploaderId + "|" + idempotencyKey));
    }

    @Override
    public Optional<Asset> findById(String assetId) {
      return Optional.ofNullable(assets.get(assetId));
    }

    @Override
    public List<Asset> findByBookId(String bookId) {
      return assets.values().stream()
          .filter(asset -> asset.bookId().equals(bookId))
          .sorted(
              Comparator.comparing(Asset::createdAt)
                  .reversed()
                  .thenComparing(Asset::id, Comparator.reverseOrder()))
          .toList();
    }
  }

  static class InMemoryAssetStorage implements io.r0ad.echobook.domain.asset.AssetStorage {
    private final Map<String, byte[]> files = new HashMap<>();

    @Override
    public String store(String bookId, String assetId, String extension, byte[] content) {
      String key = bookId + "/" + assetId + "." + extension;
      files.put(key, content);
      return key;
    }

    @Override
    public byte[] load(String storageKey) {
      return files.get(storageKey);
    }

    @Override
    public boolean exists(String storageKey) {
      return files.containsKey(storageKey);
    }

    @Override
    public void delete(String storageKey) {
      files.remove(storageKey);
    }
  }
}
