package io.r0ad.echobook.infrastructure.persistence;

import io.r0ad.echobook.domain.book.Book;
import io.r0ad.echobook.domain.book.BookMember;
import io.r0ad.echobook.domain.book.BookRepository;
import io.r0ad.echobook.domain.book.BookStatus;
import io.r0ad.echobook.domain.book.MemberRole;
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
            WHERE m.user_id = :userId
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
            SELECT COUNT(*) FROM eb_book_member WHERE book_id = :bookId AND user_id = :userId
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
            SELECT role FROM eb_book_member WHERE book_id = :bookId AND user_id = :userId
            """)
        .param("bookId", bookId)
        .param("userId", userId)
        .query(String.class)
        .optional()
        .map(MemberRole::valueOf);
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
}
