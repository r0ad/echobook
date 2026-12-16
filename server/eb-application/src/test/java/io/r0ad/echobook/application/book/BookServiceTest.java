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
