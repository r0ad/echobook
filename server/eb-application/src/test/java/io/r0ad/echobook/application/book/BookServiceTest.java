package io.r0ad.echobook.application.book;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import io.r0ad.echobook.common.BusinessException;
import io.r0ad.echobook.common.ErrorCode;
import io.r0ad.echobook.domain.book.Book;
import io.r0ad.echobook.domain.book.BookStatus;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class BookServiceTest {

  private InMemoryBookRepository repository;
  private BookService service;

  @BeforeEach
  void setUp() {
    repository = new InMemoryBookRepository();
    service = new BookService(repository, InMemoryBookRepository.fixedClock());
  }

  @Test
  void createMakesOwnerMemberAndTrimsTitle() {
    Book book = service.create("u1", "  给妈妈的书  ", null, "");

    assertThat(book.title()).isEqualTo("给妈妈的书");
    assertThat(book.status()).isEqualTo(BookStatus.DRAFTING);
    assertThat(repository.isMember(book.id(), "u1")).isTrue();
    assertThat(repository.roleOf(book.id(), "u1")).contains(io.r0ad.echobook.domain.book.MemberRole.OWNER);
  }

  @Test
  void createRejectsBlankTitle() {
    assertThatThrownBy(() -> service.create("u1", "   ", null, null))
        .isInstanceOf(BusinessException.class)
        .extracting(e -> ((BusinessException) e).errorCode())
        .isEqualTo(ErrorCode.VALIDATION_FAILED);
  }

  @Test
  void listOnlyReturnsBooksWhereUserIsMember() {
    Book mine = repository.seed("我的书", "u1");
    repository.seed("别人的书", "u2");

    assertThat(service.listForUser("u1")).extracting(Book::id).containsExactly(mine.id());
  }

  @Test
  void getForNonMemberIsNotFound() {
    Book book = repository.seed("我的书", "u1");

    assertThatThrownBy(() -> service.getForMember(book.id(), "u2"))
        .isInstanceOf(BusinessException.class)
        .extracting(e -> ((BusinessException) e).errorCode())
        .isEqualTo(ErrorCode.NOT_FOUND);
  }

  @Test
  void onlyOwnerCanAddAndManageCollaborators() {
    var users = new io.r0ad.echobook.domain.user.UserRepository() {
      public java.util.Optional<io.r0ad.echobook.domain.user.User> findById(String id) {
        return java.util.Optional.empty();
      }
      public java.util.Optional<io.r0ad.echobook.domain.user.User> findByEmail(String email) {
        return "dad@example.com".equals(email)
            ? java.util.Optional.of(new io.r0ad.echobook.domain.user.User(
                "u2", email, "爸爸", java.time.Instant.EPOCH, null))
            : java.util.Optional.empty();
      }
      public void save(io.r0ad.echobook.domain.user.User user) {}
    };
    BookService withUsers = new BookService(repository, users, InMemoryBookRepository.fixedClock());
    Book book = withUsers.create("u1", "家书", null, null);

    var added = withUsers.addMember(book.id(), "u1", " DAD@example.com ", io.r0ad.echobook.domain.book.MemberRole.COLLABORATOR);
    assertThat(added.userId()).isEqualTo("u2");
    assertThatThrownBy(() -> withUsers.addMember(
        book.id(), "u2", "dad@example.com", io.r0ad.echobook.domain.book.MemberRole.READER))
        .isInstanceOf(BusinessException.class)
        .extracting(e -> ((BusinessException) e).errorCode())
        .isEqualTo(ErrorCode.FORBIDDEN);
    withUsers.changeMemberRole(book.id(), "u1", "u2", io.r0ad.echobook.domain.book.MemberRole.STORYTELLER);
    assertThat(repository.roleOf(book.id(), "u2")).contains(io.r0ad.echobook.domain.book.MemberRole.STORYTELLER);
    withUsers.removeMember(book.id(), "u1", "u2");
    assertThat(repository.isMember(book.id(), "u2")).isFalse();
    assertThatThrownBy(() -> withUsers.removeMember(book.id(), "u1", "u1"))
        .isInstanceOf(BusinessException.class)
        .extracting(e -> ((BusinessException) e).errorCode())
        .isEqualTo(ErrorCode.FORBIDDEN);
  }

  @Test
  void readerIsReadOnlyWhileContributorsCanWrite() {
    Book book = repository.seed("家书", "u1");
    var now = java.time.Instant.parse("2026-11-25T03:00:00Z");
    repository.addMember(new io.r0ad.echobook.domain.book.BookMember(
        book.id(), "reader", io.r0ad.echobook.domain.book.MemberRole.READER, now));
    repository.addMember(new io.r0ad.echobook.domain.book.BookMember(
        book.id(), "storyteller", io.r0ad.echobook.domain.book.MemberRole.STORYTELLER, now));

    assertThatThrownBy(() -> service.requireWriter(book.id(), "reader"))
        .isInstanceOf(BusinessException.class)
        .extracting(e -> ((BusinessException) e).errorCode())
        .isEqualTo(ErrorCode.FORBIDDEN);
    service.requireWriter(book.id(), "storyteller");
    service.requireMember(book.id(), "reader");
  }

  @Test
  void roleForReturnsMemberRoleAndRejectsOutsider() {
    Book book = repository.seed("我的书", "u1");

    assertThat(service.roleFor(book.id(), "u1"))
        .isEqualTo(io.r0ad.echobook.domain.book.MemberRole.OWNER);
    assertThatThrownBy(() -> service.roleFor(book.id(), "u2"))
        .isInstanceOf(BusinessException.class)
        .extracting(e -> ((BusinessException) e).errorCode())
        .isEqualTo(ErrorCode.NOT_FOUND);
  }
}
