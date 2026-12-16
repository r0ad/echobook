package io.r0ad.echobook.application.book;

import io.r0ad.echobook.common.BusinessException;
import io.r0ad.echobook.common.ErrorCode;
import io.r0ad.echobook.domain.book.Book;
import io.r0ad.echobook.domain.book.BookMember;
import io.r0ad.echobook.domain.book.BookRepository;
import io.r0ad.echobook.domain.book.BookStatus;
import io.r0ad.echobook.domain.book.MemberRole;
import java.time.Clock;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

public class BookService {

  private final BookRepository books;
  private final Clock clock;

  public BookService(BookRepository books, Clock clock) {
    this.books = books;
    this.clock = clock;
  }

  public Book create(String userId, String title, String subtitle, String dedication) {
    Instant now = clock.instant();
    String id = UUID.randomUUID().toString();
    Book book;
    try {
      book = new Book(id, title, subtitle, dedication, userId, BookStatus.DRAFTING, now, now);
    } catch (IllegalArgumentException e) {
      throw new BusinessException(ErrorCode.VALIDATION_FAILED, e.getMessage());
    }
    books.save(book);
    books.addMember(new BookMember(id, userId, MemberRole.OWNER, now));
    return book;
  }

  public List<Book> listForUser(String userId) {
    return books.findByMember(userId);
  }

  public Book getForMember(String bookId, String userId) {
    requireMember(bookId, userId);
    return books.findById(bookId)
        .orElseThrow(() -> new BusinessException(ErrorCode.NOT_FOUND, "书不存在"));
  }

  public void requireMember(String bookId, String userId) {
    if (!books.isMember(bookId, userId)) {
      // 非成员与不存在返回同一错误，避免泄露资源是否存在
      throw new BusinessException(ErrorCode.NOT_FOUND, "书不存在");
    }
  }

  /** 返回成员在本书中的角色；非成员与不存在的书使用同一错误，避免泄露资源是否存在。 */
  public MemberRole roleFor(String bookId, String userId) {
    return books.roleOf(bookId, userId)
        .orElseThrow(() -> new BusinessException(ErrorCode.NOT_FOUND, "书不存在"));
  }
}
