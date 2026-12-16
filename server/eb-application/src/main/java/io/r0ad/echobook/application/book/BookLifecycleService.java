package io.r0ad.echobook.application.book;

import io.r0ad.echobook.common.BusinessException;
import io.r0ad.echobook.common.ErrorCode;
import io.r0ad.echobook.domain.book.BookRepository;
import io.r0ad.echobook.domain.book.MemberRole;
import io.r0ad.echobook.domain.book.TrashedBook;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.List;

/**
 * 书的可回退删除：所有者先把书移入 30 天回收站，期间可原样恢复，到期才永久清除。
 * 回收站中的书对所有普通接口都表现为不存在，只有所有者的回收站接口可见。
 */
public class BookLifecycleService {

  public static final Duration RETENTION = Duration.ofDays(30);

  private final BookRepository books;
  private final BookDeletionService deletion;
  private final Clock clock;

  public BookLifecycleService(BookRepository books, BookDeletionService deletion, Clock clock) {
    this.books = books;
    this.deletion = deletion;
    this.clock = clock;
  }

  public TrashedBook trash(String bookId, String userId) {
    MemberRole role = books.roleOf(bookId, userId)
        .orElseThrow(() -> new BusinessException(ErrorCode.NOT_FOUND, "书不存在"));
    if (role != MemberRole.OWNER) {
      throw new BusinessException(ErrorCode.FORBIDDEN, "只有所有者可以删除本书");
    }
    Instant now = clock.instant();
    if (!books.markTrashed(bookId, userId, now)) {
      throw new BusinessException(ErrorCode.NOT_FOUND, "书不存在");
    }
    return books.findById(bookId)
        .map(book -> new TrashedBook(book, now))
        .orElseThrow(() -> new BusinessException(ErrorCode.NOT_FOUND, "书不存在"));
  }

  public void restore(String bookId, String userId) {
    TrashedBook trashed = books.findTrashedById(bookId)
        .orElseThrow(() -> new BusinessException(ErrorCode.NOT_FOUND, "回收站里没有这本书"));
    if (!trashed.book().ownerId().equals(userId)) {
      throw new BusinessException(ErrorCode.FORBIDDEN, "只有所有者可以恢复本书");
    }
    if (!books.restore(bookId, clock.instant())) {
      throw new BusinessException(ErrorCode.NOT_FOUND, "回收站里没有这本书");
    }
  }

  public List<TrashedBook> listTrash(String userId) {
    return books.findTrashedByOwner(userId);
  }

  /** 永久清除已超过 30 天保留期的书，返回本次清除的本数。 */
  public int purgeExpired() {
    Instant cutoff = clock.instant().minus(RETENTION);
    int purged = 0;
    for (TrashedBook trashed : books.findTrashedBefore(cutoff)) {
      deletion.purge(trashed.book().id(), trashed.book().ownerId());
      purged++;
    }
    return purged;
  }
}
