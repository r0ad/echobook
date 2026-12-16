package io.r0ad.echobook.infrastructure.persistence;

import io.r0ad.echobook.domain.book.Book;
import io.r0ad.echobook.domain.book.BookMember;
import io.r0ad.echobook.domain.book.BookRepository;
import io.r0ad.echobook.domain.book.BookStatus;
import io.r0ad.echobook.domain.book.MemberRole;
import io.r0ad.echobook.domain.book.TrashedBook;
import java.time.Instant;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.util.List;
import java.util.Optional;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

@Repository
public class JdbcBookRepository implements BookRepository {

  private final JdbcClient jdbc;

  public JdbcBookRepository(JdbcClient jdbc) {
    this.jdbc = jdbc;
  }

  @Override
  public void save(Book book) {
    jdbc.sql("""
            INSERT INTO eb_book (id, title, subtitle, dedication, owner_id, status, created_at, updated_at)
            VALUES (:id, :title, :subtitle, :dedication, :ownerId, :status, :createdAt, :updatedAt)
            """)
        .param("id", book.id())
        .param("title", book.title())
        .param("subtitle", book.subtitle())
        .param("dedication", book.dedication())
        .param("ownerId", book.ownerId())
        .param("status", book.status().name())
        .param("createdAt", Timestamp.from(book.createdAt()))
        .param("updatedAt", Timestamp.from(book.updatedAt()))
        .update();
  }

  @Override
  public Optional<Book> findById(String bookId) {
    return jdbc.sql("SELECT * FROM eb_book WHERE id = :id")
        .param("id", bookId)
        .query((rs, rowNum) -> map(rs))
        .optional();
  }

  @Override
  public List<Book> findByMember(String userId) {
    return jdbc.sql("""
            SELECT b.* FROM eb_book b
            JOIN eb_book_member m ON m.book_id = b.id
            WHERE m.user_id = :userId AND b.trashed_at IS NULL
            ORDER BY b.updated_at DESC
            """)
        .param("userId", userId)
        .query((rs, rowNum) -> map(rs))
        .list();
  }

  @Override
  public void addMember(BookMember member) {
    jdbc.sql("""
            INSERT INTO eb_book_member (book_id, user_id, role, created_at)
            VALUES (:bookId, :userId, :role, :createdAt)
            """)
        .param("bookId", member.bookId())
        .param("userId", member.userId())
        .param("role", member.role().name())
        .param("createdAt", Timestamp.from(member.createdAt()))
        .update();
  }

  @Override
  public boolean isMember(String bookId, String userId) {
    Integer count = jdbc.sql("""
            SELECT COUNT(*) FROM eb_book_member m
            JOIN eb_book b ON b.id = m.book_id
            WHERE m.book_id = :bookId AND m.user_id = :userId AND b.trashed_at IS NULL
            """)
        .param("bookId", bookId)
        .param("userId", userId)
        .query(Integer.class)
        .single();
    return count != null && count > 0;
  }

  @Override
  public Optional<MemberRole> roleOf(String bookId, String userId) {
    return jdbc.sql("""
            SELECT m.role FROM eb_book_member m
            JOIN eb_book b ON b.id = m.book_id
            WHERE m.book_id = :bookId AND m.user_id = :userId AND b.trashed_at IS NULL
            """)
        .param("bookId", bookId)
        .param("userId", userId)
        .query(String.class)
        .optional()
        .map(MemberRole::valueOf);
  }

  @Override
  public List<BookMember> listMembers(String bookId) {
    return jdbc.sql("""
            SELECT book_id, user_id, role, created_at FROM eb_book_member
            WHERE book_id = :bookId ORDER BY created_at, user_id
            """)
        .param("bookId", bookId)
        .query((rs, rowNum) -> new BookMember(
            rs.getString("book_id"),
            rs.getString("user_id"),
            MemberRole.valueOf(rs.getString("role")),
            rs.getTimestamp("created_at").toInstant()))
        .list();
  }

  @Override
  public boolean markTrashed(String bookId, String trashedBy, Instant trashedAt) {
    return jdbc.sql("""
            UPDATE eb_book SET trashed_at = :trashedAt, trashed_by = :trashedBy, updated_at = :trashedAt
            WHERE id = :id AND trashed_at IS NULL
            """)
        .param("trashedAt", Timestamp.from(trashedAt))
        .param("trashedBy", trashedBy)
        .param("id", bookId)
        .update() == 1;
  }

  @Override
  public boolean restore(String bookId, Instant restoredAt) {
    return jdbc.sql("""
            UPDATE eb_book SET trashed_at = NULL, trashed_by = NULL, updated_at = :restoredAt
            WHERE id = :id AND trashed_at IS NOT NULL
            """)
        .param("restoredAt", Timestamp.from(restoredAt))
        .param("id", bookId)
        .update() == 1;
  }

  @Override
  public List<TrashedBook> findTrashedByOwner(String ownerId) {
    return jdbc.sql("""
            SELECT * FROM eb_book
            WHERE owner_id = :ownerId AND trashed_at IS NOT NULL
            ORDER BY trashed_at DESC
            """)
        .param("ownerId", ownerId)
        .query((rs, rowNum) -> mapTrashed(rs))
        .list();
  }

  @Override
  public void updateMemberRole(String bookId, String userId, MemberRole role) {
    int updated = jdbc.sql("""
            UPDATE eb_book_member SET role = :role
            WHERE book_id = :bookId AND user_id = :userId AND role <> 'OWNER'
            """)
        .param("role", role.name())
        .param("bookId", bookId)
        .param("userId", userId)
        .update();
    if (updated == 0) {
      throw new IllegalStateException("成员不存在或为所有者");
    }
  }

  @Override
  public void removeMember(String bookId, String userId) {
    jdbc.sql("""
            DELETE FROM eb_book_member
            WHERE book_id = :bookId AND user_id = :userId AND role <> 'OWNER'
            """)
        .param("bookId", bookId)
        .param("userId", userId)
        .update();
  }

  @Override
  public Optional<TrashedBook> findTrashedById(String bookId) {
    return jdbc.sql("SELECT * FROM eb_book WHERE id = :id AND trashed_at IS NOT NULL")
        .param("id", bookId)
        .query((rs, rowNum) -> mapTrashed(rs))
        .optional();
  }

  @Override
  public List<TrashedBook> findTrashedBefore(Instant cutoff) {
    return jdbc.sql("""
            SELECT * FROM eb_book
            WHERE trashed_at IS NOT NULL AND trashed_at <= :cutoff
            ORDER BY trashed_at ASC
            """)
        .param("cutoff", Timestamp.from(cutoff))
        .query((rs, rowNum) -> mapTrashed(rs))
        .list();
  }

  @Override
  @Transactional
  public void deleteCascade(String bookId) {
    for (String sql : List.of(
        "DELETE FROM eb_story_confirmation WHERE book_id = :id",
        "DELETE FROM eb_outline_node WHERE book_id = :id",
        "DELETE FROM eb_outline_version WHERE book_id = :id",
        "DELETE FROM eb_draft_paragraph WHERE draft_id IN (SELECT id FROM eb_draft WHERE book_id = :id)",
        "DELETE FROM eb_draft WHERE book_id = :id",
        "DELETE FROM eb_memory WHERE book_id = :id",
        "DELETE FROM eb_message WHERE conversation_id IN (SELECT id FROM eb_conversation WHERE book_id = :id)",
        "DELETE FROM eb_conversation WHERE book_id = :id",
        "DELETE FROM eb_asset WHERE book_id = :id",
        "DELETE FROM eb_story WHERE book_id = :id",
        "DELETE FROM eb_book_member WHERE book_id = :id",
        "DELETE FROM eb_book WHERE id = :id")) {
      jdbc.sql(sql).param("id", bookId).update();
    }
  }

  private static Book map(ResultSet rs) throws SQLException {
    return new Book(
        rs.getString("id"),
        rs.getString("title"),
        rs.getString("subtitle"),
        rs.getString("dedication"),
        rs.getString("owner_id"),
        BookStatus.valueOf(rs.getString("status")),
        rs.getTimestamp("created_at").toInstant(),
        rs.getTimestamp("updated_at").toInstant());
  }

  private static TrashedBook mapTrashed(ResultSet rs) throws SQLException {
    return new TrashedBook(map(rs), rs.getTimestamp("trashed_at").toInstant());
  }
}
