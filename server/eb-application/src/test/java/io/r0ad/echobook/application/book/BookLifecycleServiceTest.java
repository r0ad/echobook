package io.r0ad.echobook.application.book;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import io.r0ad.echobook.common.BusinessException;
import io.r0ad.echobook.common.ErrorCode;
import io.r0ad.echobook.domain.asset.Asset;
import io.r0ad.echobook.domain.asset.AssetRepository;
import io.r0ad.echobook.domain.asset.AssetStorage;
import io.r0ad.echobook.domain.book.Book;
import io.r0ad.echobook.domain.book.BookMember;
import io.r0ad.echobook.domain.book.MemberRole;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.Test;

class BookLifecycleServiceTest {
  private static final Instant T0 = Instant.parse("2026-01-01T00:00:00Z");

  private static final class MutableClock extends Clock {
    private Instant now = T0;
    @Override public ZoneId getZone() { return ZoneOffset.UTC; }
    @Override public Clock withZone(ZoneId zone) { return this; }
    @Override public Instant instant() { return now; }
    void advance(Duration d) { now = now.plus(d); }
  }

  private static BookDeletionService deletion(InMemoryBookRepository books) {
    AssetRepository assets = new AssetRepository() {
      public void save(Asset a) {}
      public Optional<Asset> findById(String id) { return Optional.empty(); }
      public List<Asset> findByBookId(String id) { return List.of(); }
    };
    AssetStorage storage = new AssetStorage() {
      public String store(String b, String a, String e, byte[] c) { return ""; }
      public byte[] load(String key) { return null; }
      public boolean exists(String key) { return false; }
      public void delete(String key) {}
    };
    return new BookDeletionService(books, assets, storage);
  }

  private static ErrorCode errorOf(Runnable r) {
    try { r.run(); } catch (BusinessException e) { return e.errorCode(); }
    throw new AssertionError("expected BusinessException");
  }

  @Test
  void trashHidesBookFromEveryNormalViewAndOwnerCanRestoreItIntact() {
    InMemoryBookRepository books = new InMemoryBookRepository();
    MutableClock clock = new MutableClock();
    BookLifecycleService service = new BookLifecycleService(books, deletion(books), clock);
    Book book = books.seed("家书", "owner");
    books.addMember(new BookMember(book.id(), "helper", MemberRole.COLLABORATOR, T0));

    assertThat(errorOf(() -> service.trash(book.id(), "helper"))).isEqualTo(ErrorCode.FORBIDDEN);
    assertThat(errorOf(() -> service.trash(book.id(), "stranger"))).isEqualTo(ErrorCode.NOT_FOUND);
    var trashed = service.trash(book.id(), "owner");
    assertThat(trashed.trashedAt()).isEqualTo(T0);
    assertThat(books.findByMember("owner")).isEmpty();
    assertThat(books.findByMember("helper")).isEmpty();
    assertThat(books.isMember(book.id(), "owner")).isFalse();
    assertThat(service.listTrash("owner")).hasSize(1);
    assertThat(service.listTrash("helper")).isEmpty();
    assertThat(errorOf(() -> service.trash(book.id(), "owner"))).isEqualTo(ErrorCode.NOT_FOUND);

    // 协作者可在回收站地址上尝试恢复，但只有所有者有权限。
    assertThat(errorOf(() -> service.restore(book.id(), "helper"))).isEqualTo(ErrorCode.FORBIDDEN);
    service.restore(book.id(), "owner");
    assertThat(books.findByMember("owner")).extracting(Book::id).containsExactly(book.id());
    assertThat(books.findByMember("helper")).hasSize(1);
    assertThat(service.listTrash("owner")).isEmpty();
    assertThat(errorOf(() -> service.restore(book.id(), "owner"))).isEqualTo(ErrorCode.NOT_FOUND);
  }

  @Test
  void expiredBookIsPurgedOnlyAfterFullThirtyDaysAndUnexpiredStays() {
    InMemoryBookRepository books = new InMemoryBookRepository();
    MutableClock clock = new MutableClock();
    BookLifecycleService service = new BookLifecycleService(books, deletion(books), clock);
    Book old = books.seed("旧书", "owner");
    service.trash(old.id(), "owner");
    clock.advance(Duration.ofDays(10));
    Book recent = books.seed("新书", "owner");
    service.trash(recent.id(), "owner");

    // 第一本已存放 29 天 23:59:59，第二本只存放了 19 天 23:59:59。
    clock.advance(Duration.ofDays(19).plusHours(23).plusMinutes(59).plusSeconds(59));
    assertThat(service.purgeExpired()).isZero();
    clock.advance(Duration.ofSeconds(1));
    assertThat(service.purgeExpired()).isEqualTo(1);
    assertThat(books.findById(old.id())).isEmpty();
    assertThat(books.findById(recent.id())).isPresent();
    assertThat(books.findTrashedById(recent.id())).isPresent();
    assertThat(service.purgeExpired()).isZero();
  }
}
