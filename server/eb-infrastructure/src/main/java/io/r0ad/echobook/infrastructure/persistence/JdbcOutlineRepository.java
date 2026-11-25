package io.r0ad.echobook.infrastructure.persistence;

import io.r0ad.echobook.domain.outline.Outline;
import io.r0ad.echobook.domain.outline.OutlineNode;
import io.r0ad.echobook.domain.outline.OutlineNodeType;
import io.r0ad.echobook.domain.outline.OutlineRepository;
import io.r0ad.echobook.domain.outline.OutlineTheme;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

@Repository
public class JdbcOutlineRepository implements OutlineRepository {

  private final JdbcClient jdbc;

  public JdbcOutlineRepository(JdbcClient jdbc) {
    this.jdbc = jdbc;
  }

  @Override
  public void save(Outline outline) {
    jdbc.sql("""
            INSERT INTO eb_outline_version (book_id, version, created_at)
            VALUES (:bookId, :version, :createdAt)
            """)
        .param("bookId", outline.bookId())
        .param("version", outline.version())
        .param("createdAt", Timestamp.from(outline.createdAt()))
        .update();
    for (OutlineNode node : outline.nodes()) {
      jdbc.sql("""
              INSERT INTO eb_outline_node
                (id, book_id, version, node_type, theme, parent_id, story_id, order_no, title, created_at)
              VALUES
                (:id, :bookId, :version, :type, :theme, :parentId, :storyId, :orderNo, :title, :createdAt)
              """)
          .param("id", node.id())
          .param("bookId", node.bookId())
          .param("version", node.version())
          .param("type", node.type().name())
          .param("theme", node.theme() == null ? null : node.theme().name())
          .param("parentId", node.parentId())
          .param("storyId", node.storyId())
          .param("orderNo", node.orderNo())
          .param("title", node.title())
          .param("createdAt", Timestamp.from(node.createdAt()))
          .update();
    }
  }

  @Override
  public Optional<Outline> find(String bookId, int version) {
    Optional<Instant> createdAt = jdbc.sql("""
            SELECT created_at FROM eb_outline_version WHERE book_id = :bookId AND version = :version
            """)
        .param("bookId", bookId)
        .param("version", version)
        .query((rs, rowNum) -> rs.getTimestamp("created_at").toInstant())
        .optional();
    if (createdAt.isEmpty()) {
      return Optional.empty();
    }
    List<OutlineNode> nodes = jdbc.sql("""
            SELECT * FROM eb_outline_node
            WHERE book_id = :bookId AND version = :version
            ORDER BY order_no, id
            """)
        .param("bookId", bookId)
        .param("version", version)
        .query(this::mapNode)
        .list();
    return Optional.of(new Outline(bookId, version, nodes, createdAt.get()));
  }

  @Override
  public Optional<Outline> findLatest(String bookId) {
    return jdbc.sql("""
            SELECT version FROM eb_outline_version
            WHERE book_id = :bookId ORDER BY version DESC LIMIT 1
            """)
        .param("bookId", bookId)
        .query(Integer.class)
        .optional()
        .flatMap(version -> find(bookId, version));
  }

  @Override
  public int nextVersion(String bookId) {
    Integer max = jdbc.sql("SELECT COALESCE(MAX(version), 0) FROM eb_outline_version WHERE book_id = :bookId")
        .param("bookId", bookId)
        .query(Integer.class)
        .single();
    return (max == null ? 0 : max) + 1;
  }

  private OutlineNode mapNode(ResultSet rs, int rowNum) throws SQLException {
    String theme = rs.getString("theme");
    String type = rs.getString("node_type");
    return new OutlineNode(
        rs.getString("id"),
        rs.getString("book_id"),
        rs.getInt("version"),
        OutlineNodeType.valueOf(type),
        theme == null ? null : OutlineTheme.valueOf(theme),
        rs.getString("parent_id"),
        rs.getString("story_id"),
        rs.getInt("order_no"),
        rs.getString("title"),
        rs.getTimestamp("created_at").toInstant());
  }
}
