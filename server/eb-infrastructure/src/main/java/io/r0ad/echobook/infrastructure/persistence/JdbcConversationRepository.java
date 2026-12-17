package io.r0ad.echobook.infrastructure.persistence;

import io.r0ad.echobook.domain.conversation.Conversation;
import io.r0ad.echobook.domain.conversation.ConversationRepository;
import io.r0ad.echobook.domain.conversation.ConversationState;
import io.r0ad.echobook.domain.conversation.Message;
import io.r0ad.echobook.domain.conversation.MessageRole;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.util.List;
import java.util.Optional;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

/**
 * 会话与消息的 JDBC 仓储。
 *
 * <p>可空文本列以空串落库（领域对象会把空串归一为 null），避免不同数据库对 setNull 的类型推断差异；H2 与 MySQL 行为一致。
 */
@Repository
public class JdbcConversationRepository implements ConversationRepository {

  private final JdbcClient jdbc;

  public JdbcConversationRepository(JdbcClient jdbc) {
    this.jdbc = jdbc;
  }

  @Override
  public void save(Conversation conversation) {
    int updated =
        jdbc.sql(
                """
                UPDATE eb_conversation
                   SET book_id = :bookId,
                       storyteller_id = :storytellerId,
                       state = :state,
                       last_turn_id = :lastTurnId,
                       summary = :summary,
                       updated_at = :updatedAt
                 WHERE id = :id
                """)
            .param("id", conversation.id())
            .param("bookId", conversation.bookId())
            .param("storytellerId", text(conversation.storytellerId()))
            .param("state", conversation.state().name())
            .param("lastTurnId", text(conversation.lastTurnId()))
            .param("summary", text(conversation.summary()))
            .param("updatedAt", Timestamp.from(conversation.updatedAt()))
            .update();
    if (updated == 0) {
      jdbc.sql(
              """
              INSERT INTO eb_conversation
                  (id, book_id, storyteller_id, state, last_turn_id, summary, created_at, updated_at)
              VALUES
                  (:id, :bookId, :storytellerId, :state, :lastTurnId, :summary, :createdAt, :updatedAt)
              """)
          .param("id", conversation.id())
          .param("bookId", conversation.bookId())
          .param("storytellerId", text(conversation.storytellerId()))
          .param("state", conversation.state().name())
          .param("lastTurnId", text(conversation.lastTurnId()))
          .param("summary", text(conversation.summary()))
          .param("createdAt", Timestamp.from(conversation.createdAt()))
          .param("updatedAt", Timestamp.from(conversation.updatedAt()))
          .update();
    }
  }

  @Override
  public Optional<Conversation> findById(String conversationId) {
    return jdbc.sql("SELECT * FROM eb_conversation WHERE id = :id")
        .param("id", conversationId)
        .query((rs, rowNum) -> mapConversation(rs))
        .optional();
  }

  @Override
  public void append(Message message) {
    jdbc.sql(
            """
            INSERT INTO eb_message (id, conversation_id, turn_id, role, content, created_at)
            VALUES (:id, :conversationId, :turnId, :role, :content, :createdAt)
            """)
        .param("id", message.id())
        .param("conversationId", message.conversationId())
        .param("turnId", message.turnId())
        .param("role", message.role().name())
        .param("content", message.content())
        .param("createdAt", Timestamp.from(message.createdAt()))
        .update();
  }

  @Override
  public List<Message> listMessages(String conversationId, int limit) {
    return jdbc.sql(
            """
            SELECT * FROM eb_message
             WHERE conversation_id = :conversationId
             ORDER BY created_at ASC, id ASC
             LIMIT :limit
            """)
        .param("conversationId", conversationId)
        .param("limit", Math.max(1, limit))
        .query((rs, rowNum) -> mapMessage(rs))
        .list();
  }

  @Override
  public List<Message> listUserMessages(String conversationId) {
    return jdbc.sql(
            """
            SELECT * FROM eb_message
             WHERE conversation_id = :conversationId AND role = :role
             ORDER BY created_at ASC, id ASC
            """)
        .param("conversationId", conversationId)
        .param("role", MessageRole.USER.name())
        .query((rs, rowNum) -> mapMessage(rs))
        .list();
  }

  @Override
  public int countAssistantMessages(String conversationId) {
    Integer count =
        jdbc.sql(
                """
                SELECT COUNT(*) FROM eb_message
                 WHERE conversation_id = :conversationId AND role = :role
                """)
            .param("conversationId", conversationId)
            .param("role", MessageRole.ASSISTANT.name())
            .query(Integer.class)
            .single();
    return count == null ? 0 : count;
  }

  @Override
  public Optional<Message> findLastAssistantMessage(String conversationId) {
    return jdbc.sql(
            """
            SELECT * FROM eb_message
             WHERE conversation_id = :conversationId AND role = :role
             ORDER BY created_at DESC, id DESC
             LIMIT 1
            """)
        .param("conversationId", conversationId)
        .param("role", MessageRole.ASSISTANT.name())
        .query((rs, rowNum) -> mapMessage(rs))
        .optional();
  }

  @Override
  public Optional<Conversation> findLatestSummary(String bookId, String excludeConversationId) {
    return jdbc.sql(
            """
            SELECT * FROM eb_conversation
             WHERE book_id = :bookId AND id <> :excludeId AND summary <> ''
             ORDER BY updated_at DESC, id DESC
             LIMIT 1
            """)
        .param("bookId", bookId)
        .param("excludeId", excludeConversationId)
        .query((rs, rowNum) -> mapConversation(rs))
        .optional();
  }

  private static Conversation mapConversation(ResultSet rs) throws SQLException {
    return new Conversation(
        rs.getString("id"),
        rs.getString("book_id"),
        rs.getString("storyteller_id"),
        ConversationState.valueOf(rs.getString("state")),
        rs.getString("last_turn_id"),
        rs.getTimestamp("created_at").toInstant(),
        rs.getTimestamp("updated_at").toInstant(),
        rs.getString("summary"));
  }

  private static Message mapMessage(ResultSet rs) throws SQLException {
    return new Message(
        rs.getString("id"),
        rs.getString("conversation_id"),
        rs.getString("turn_id"),
        MessageRole.valueOf(rs.getString("role")),
        rs.getString("content"),
        rs.getTimestamp("created_at").toInstant());
  }

  private static String text(String value) {
    return value == null ? "" : value;
  }
}
