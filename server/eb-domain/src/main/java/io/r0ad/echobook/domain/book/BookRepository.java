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

  default List<BookMember> listMembers(String bookId) {
    throw new UnsupportedOperationException("listMembers");
  }

  default void updateMemberRole(String bookId, String userId, MemberRole role) {
    throw new UnsupportedOperationException("updateMemberRole");
  }

  default void removeMember(String bookId, String userId) {
    throw new UnsupportedOperationException("removeMember");
  }
}
