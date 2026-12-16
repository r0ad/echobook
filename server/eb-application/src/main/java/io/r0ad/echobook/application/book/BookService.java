package io.r0ad.echobook.application.book;

import io.r0ad.echobook.common.BusinessException;
import io.r0ad.echobook.common.ErrorCode;
import io.r0ad.echobook.domain.book.Book;
import io.r0ad.echobook.domain.book.BookMember;
import io.r0ad.echobook.domain.book.BookRepository;
import io.r0ad.echobook.domain.book.BookStatus;
import io.r0ad.echobook.domain.book.MemberRole;
import io.r0ad.echobook.domain.user.UserRepository;
import java.util.Locale;
import java.time.Clock;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

public class BookService {

  private final BookRepository books;
  private final UserRepository users;
  private final Clock clock;

  public BookService(BookRepository books, Clock clock) {
    this(books, null, clock);
  }

  public BookService(BookRepository books, UserRepository users, Clock clock) {
    this.books = books;
    this.users = users;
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

  /** 读者只能查看；所有者、协作者与讲述者可以贡献和编辑本书内容。 */
  public void requireWriter(String bookId, String userId) {
    MemberRole role = books.roleOf(bookId, userId)
        .orElseThrow(() -> new BusinessException(ErrorCode.NOT_FOUND, "书不存在"));
    if (role == MemberRole.READER) {
      throw new BusinessException(ErrorCode.FORBIDDEN, "读者不能修改本书内容");
    }
  }

  public List<BookMember> listMembers(String bookId, String actorId) {
    requireMember(bookId, actorId);
    return books.listMembers(bookId);
  }

  public BookMember addMember(String bookId, String actorId, String email, MemberRole role) {
    requireOwner(bookId, actorId);
    if (users == null) {
      throw new IllegalStateException("用户仓库未配置");
    }
    if (role == null || role == MemberRole.OWNER) {
      throw new BusinessException(ErrorCode.VALIDATION_FAILED, "只能添加协作者、讲述者或读者");
    }
    String normalized = email == null ? "" : email.strip().toLowerCase(Locale.ROOT);
    var user = users.findByEmail(normalized)
        .orElseThrow(() -> new BusinessException(ErrorCode.NOT_FOUND, "该邮箱尚未注册"));
    if (books.isMember(bookId, user.id())) {
      throw new BusinessException(ErrorCode.VALIDATION_FAILED, "该用户已经是本书成员");
    }
    BookMember member = new BookMember(bookId, user.id(), role, clock.instant());
    books.addMember(member);
    return member;
  }

  public void changeMemberRole(
      String bookId, String actorId, String targetUserId, MemberRole role) {
    requireOwner(bookId, actorId);
    if (role == null || role == MemberRole.OWNER) {
      throw new BusinessException(ErrorCode.VALIDATION_FAILED, "不能授予所有者角色");
    }
    if (!books.isMember(bookId, targetUserId)) {
      throw new BusinessException(ErrorCode.NOT_FOUND, "成员不存在");
    }
    if (books.roleOf(bookId, targetUserId).orElseThrow() == MemberRole.OWNER) {
      throw new BusinessException(ErrorCode.FORBIDDEN, "不能修改所有者的角色");
    }
    books.updateMemberRole(bookId, targetUserId, role);
  }

  public void removeMember(String bookId, String actorId, String targetUserId) {
    requireOwner(bookId, actorId);
    if (!books.isMember(bookId, targetUserId)) {
      throw new BusinessException(ErrorCode.NOT_FOUND, "成员不存在");
    }
    if (books.roleOf(bookId, targetUserId).orElseThrow() == MemberRole.OWNER) {
      throw new BusinessException(ErrorCode.FORBIDDEN, "不能移除本书所有者");
    }
    books.removeMember(bookId, targetUserId);
  }

  private void requireOwner(String bookId, String actorId) {
    MemberRole role = books.roleOf(bookId, actorId)
        .orElseThrow(() -> new BusinessException(ErrorCode.NOT_FOUND, "书不存在"));
    if (role != MemberRole.OWNER) {
      throw new BusinessException(ErrorCode.FORBIDDEN, "只有所有者可以管理成员");
    }
  }

  /** 返回成员在本书中的角色；非成员与不存在的书使用同一错误，避免泄露资源是否存在。 */
  public MemberRole roleFor(String bookId, String userId) {
    return books.roleOf(bookId, userId)
        .orElseThrow(() -> new BusinessException(ErrorCode.NOT_FOUND, "书不存在"));
  }
}
