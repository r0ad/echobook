package io.r0ad.echobook.domain.book;

import java.time.Instant;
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

  default void deleteCascade(String bookId) {
    throw new UnsupportedOperationException("deleteCascade");
  }

  /** 移入回收站：只对仍在书架上的书生效。 */
  default boolean markTrashed(String bookId, String trashedBy, Instant trashedAt) {
    throw new UnsupportedOperationException("markTrashed");
  }

  /** 从回收站恢复：只对回收站里的书生效。 */
  default boolean restore(String bookId, Instant restoredAt) {
    throw new UnsupportedOperationException("restore");
  }

  /** 某位所有者回收站里的书，按移入时间倒序。 */
  default List<TrashedBook> findTrashedByOwner(String ownerId) {
    return List.of();
  }

  /** 含回收站状态的书；普通成员接口应继续通过 {@link #isMember} / {@link #roleOf} 拦截。 */
  default Optional<TrashedBook> findTrashedById(String bookId) {
    return Optional.empty();
  }

  /** 移入时间早于或等于 cutoff 的回收站书籍，供到期自动清理使用。 */
  default List<TrashedBook> findTrashedBefore(Instant cutoff) {
    return List.of();
  }
}
