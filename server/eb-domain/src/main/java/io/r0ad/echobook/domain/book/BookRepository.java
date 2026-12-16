package io.r0ad.echobook.domain.book;

import java.util.List;
import java.util.Optional;

public interface BookRepository {

  void save(Book book);

  Optional<Book> findById(String bookId);

  List<Book> findByMember(String userId);

  void addMember(BookMember member);

  boolean isMember(String bookId, String userId);

  Optional<MemberRole> roleOf(String bookId, String userId);

  default void deleteCascade(String bookId) {
    throw new UnsupportedOperationException("deleteCascade");
  }
}
