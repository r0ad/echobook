package io.r0ad.echobook.infrastructure.persistence;

import io.r0ad.echobook.domain.memory.Memory;
import io.r0ad.echobook.domain.memory.MemoryRepository;
import io.r0ad.echobook.domain.memory.MemoryStatus;
import io.r0ad.echobook.domain.memory.MemoryType;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.stream.Collectors;
import java.util.stream.IntStream;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

@Repository
public class JdbcMemoryRepository implements MemoryRepository {

  private final JdbcClient jdbc;

  public JdbcMemoryRepository(JdbcClient jdbc) {
    this.jdbc = jdbc;
  }

  @Override
  public Memory save(Memory memory) {
    int updated =
        jdbc.sql(
                """
                UPDATE eb_memory
                   SET type = :type,
                       memory_value = :value,
                       normalized_value = :normalizedValue,
                       quote = :quote,
                       status = :status,
                       updated_at = :updatedAt
                 WHERE id = :id
                """)
            .param("id", memory.id())
            .param("type", memory.type().name())
            .param("value", memory.value())
            .param("normalizedValue", memory.normalizedValue())
            .param("quote", memory.quote())
            .param("status", memory.status().name())
            .param("updatedAt", Timestamp.from(memory.updatedAt()))
            .update();
    if (updated == 0) {
      jdbc.sql(
              """
              INSERT INTO eb_memory
                  (id, book_id, story_id, type, memory_value, normalized_value, quote, status,
                   created_at, updated_at)
              VALUES
                  (:id, :bookId, :storyId, :type, :value, :normalizedValue, :quote, :status,
                   :createdAt, :updatedAt)
              """)
          .param("id", memory.id())
          .param("bookId", memory.bookId())
          .param("storyId", memory.storyId())
          .param("type", memory.type().name())
          .param("value", memory.value())
          .param("normalizedValue", memory.normalizedValue())
          .param("quote", memory.quote())
          .param("status", memory.status().name())
          .param("createdAt", Timestamp.from(memory.createdAt()))
          .param("updatedAt", Timestamp.from(memory.updatedAt()))
          .update();
    }
    return memory;
  }

  @Override
  public Optional<Memory> findById(String id) {
    return jdbc.sql("SELECT * FROM eb_memory WHERE id = :id")
        .param("id", id)
        .query((rs, rowNum) -> map(rs))
        .optional();
  }

  @Override
  public Optional<Memory> findBySource(String storyId, MemoryType type, String normalizedValue) {
    return jdbc.sql(
            """
            SELECT * FROM eb_memory
             WHERE story_id = :storyId AND type = :type AND normalized_value = :normalizedValue
            """)
        .param("storyId", storyId)
        .param("type", type.name())
        .param("normalizedValue", normalizedValue)
        .query((rs, rowNum) -> map(rs))
        .optional();
  }

  @Override
  public List<Memory> listByBook(String bookId, Collection<MemoryStatus> statuses) {
    if (statuses == null || statuses.isEmpty()) {
      return List.of();
    }
    List<String> names = statuses.stream().map(Enum::name).toList();
    String placeholders = IntStream.range(0, names.size())
        .mapToObj(i -> ":status" + i)
        .collect(Collectors.joining(", "));
    JdbcClient.StatementSpec spec = jdbc.sql(
            "SELECT * FROM eb_memory WHERE book_id = :bookId AND status IN ("
                + placeholders
                + ") ORDER BY created_at, id")
        .param("bookId", bookId);
    for (int i = 0; i < names.size(); i++) {
      spec = spec.param("status" + i, names.get(i));
    }
    return spec.query((rs, rowNum) -> map(rs)).list();
  }

  @Override
  public List<Memory> listByStory(String storyId) {
    return jdbc.sql("SELECT * FROM eb_memory WHERE story_id = :storyId ORDER BY created_at, id")
        .param("storyId", storyId)
        .query((rs, rowNum) -> map(rs))
        .list();
  }

  private static Memory map(ResultSet rs) throws SQLException {
    return new Memory(
        rs.getString("id"),
        rs.getString("book_id"),
        rs.getString("story_id"),
        MemoryType.valueOf(rs.getString("type")),
        rs.getString("memory_value"),
        rs.getString("normalized_value"),
        rs.getString("quote"),
        MemoryStatus.valueOf(rs.getString("status")),
        rs.getTimestamp("created_at").toInstant(),
        rs.getTimestamp("updated_at").toInstant());
  }
}
