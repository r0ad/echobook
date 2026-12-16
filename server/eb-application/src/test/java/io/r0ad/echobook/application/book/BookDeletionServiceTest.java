package io.r0ad.echobook.application.book;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import io.r0ad.echobook.common.BusinessException;
import io.r0ad.echobook.common.ErrorCode;
import io.r0ad.echobook.domain.asset.Asset;
import io.r0ad.echobook.domain.asset.AssetRepository;
import io.r0ad.echobook.domain.asset.AssetStorage;
import io.r0ad.echobook.domain.book.Book;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.Test;

class BookDeletionServiceTest {
  @Test
  void ownerPurgesBookRowsAndPhotoFilesButMemberCannot() {
    InMemoryBookRepository books = new InMemoryBookRepository();
    Book book = books.seed("家书", "owner");
    List<String> deleted = new ArrayList<>();
    Asset asset = new Asset("a1", book.id(), "owner", "a.png", "image/png", 1, "hash",
        1, 1, "key/a1.png", Instant.EPOCH);
    AssetRepository assets = new AssetRepository() {
      public void save(Asset a) {}
      public Optional<Asset> findById(String id) { return Optional.empty(); }
      public List<Asset> findByBookId(String id) { return List.of(asset); }
    };
    AssetStorage storage = new AssetStorage() {
      public String store(String b, String a, String e, byte[] c) { return ""; }
      public byte[] load(String key) { return null; }
      public boolean exists(String key) { return false; }
      public void delete(String key) { deleted.add(key); }
    };
    var service = new BookDeletionService(books, assets, storage);
    books.addMember(new io.r0ad.echobook.domain.book.BookMember(
        book.id(), "helper", io.r0ad.echobook.domain.book.MemberRole.COLLABORATOR, Instant.EPOCH));

    assertThatThrownBy(() -> service.purge(book.id(), "stranger"))
        .isInstanceOf(BusinessException.class)
        .extracting(e -> ((BusinessException) e).errorCode()).isEqualTo(ErrorCode.NOT_FOUND);
    assertThatThrownBy(() -> service.purge(book.id(), "helper"))
        .isInstanceOf(BusinessException.class)
        .extracting(e -> ((BusinessException) e).errorCode()).isEqualTo(ErrorCode.FORBIDDEN);
    service.purge(book.id(), "owner");
    assertThat(books.findById(book.id())).isEmpty();
    assertThat(books.isMember(book.id(), "owner")).isFalse();
    assertThat(deleted).containsExactly("key/a1.png");
  }
}
