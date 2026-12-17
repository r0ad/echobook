package io.r0ad.echobook.infrastructure.persistence;

import static org.assertj.core.api.Assertions.assertThat;

import io.r0ad.echobook.domain.conversation.Conversation;
import io.r0ad.echobook.domain.conversation.ConversationState;
import io.r0ad.echobook.domain.conversation.Message;
import java.time.Instant;
import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.jdbc.datasource.DriverManagerDataSource;

class JdbcConversationRepositoryTest {

  private static JdbcClient jdbc;
  private static JdbcConversationRepository repository;

  @BeforeAll
  static void migrateSchema() {
    DriverManagerDataSource dataSource = new DriverManagerDataSource();
    dataSource.setUrl("jdbc:h2:mem:conversation_repo;MODE=MySQL;DB_CLOSE_DELAY=-1;DATABASE_TO_LOWER=TRUE");
    dataSource.setUsername("sa");
    dataSource.setPassword("");
    Flyway.configure().dataSource(dataSource).locations("classpath:db/migration").load().migrate();
    jdbc = JdbcClient.create(dataSource);
    repository = new JdbcConversationRepository(jdbc);
  }

  @BeforeEach
  void cleanTables() {
    jdbc.sql("DELETE FROM eb_message").update();
    jdbc.sql("DELETE FROM eb_conversation").update();
  }

  @Test
  void savesAndFindsConversationWithNullableFields() {
    Instant now = Instant.parse("2026-11-25T01:00:00Z");
    Conversation conversation =
        Conversation.create("c1", "b1", null, now).withLastTurn("t0", now.plusSeconds(1));

    repository.save(conversation);

    Conversation loaded = repository.findById("c1").orElseThrow();
    assertThat(loaded.bookId()).isEqualTo("b1");
    assertThat(loaded.storytellerId()).isNull();
    assertThat(loaded.lastTurnId()).isEqualTo("t0");
    assertThat(loaded.state()).isEqualTo(ConversationState.IDLE);
  }

  @Test
  void updatingStatePersistsWithoutDuplicatingRow() {
    Instant now = Instant.parse("2026-11-25T01:00:00Z");
    Conversation conversation = Conversation.create("c1", "b1", "u1", now);
    repository.save(conversation);

    repository.save(conversation.withState(ConversationState.PAUSED, now.plusSeconds(5)));

    Conversation loaded = repository.findById("c1").orElseThrow();
    assertThat(loaded.state()).isEqualTo(ConversationState.PAUSED);
    assertThat(repository.findById("c1").orElseThrow().storytellerId()).isEqualTo("u1");
  }

  @Test
  void persistsSummaryAndFindsLatestFromAnotherConversation() {
    Instant now = Instant.parse("2026-11-25T01:00:00Z");
    repository.save(Conversation.create("c1", "b1", null, now));
    repository.save(Conversation.create("c2", "b1", null, now.plusSeconds(1)));
    repository.save(Conversation.create("c3", "b2", null, now.plusSeconds(2)));

    repository.save(
        Conversation.create("c1", "b1", null, now).withSummary("那年我十岁", now.plusSeconds(3)));
    repository.save(
        Conversation.create("c2", "b1", null, now).withSummary("后来搬去了城北", now.plusSeconds(4)));
    repository.save(
        Conversation.create("c3", "b2", null, now).withSummary("另一本书", now.plusSeconds(5)));

    assertThat(repository.findById("c1").orElseThrow().summary()).isEqualTo("那年我十岁");
    assertThat(repository.findLatestSummary("b1", "c2").orElseThrow().id()).isEqualTo("c1");
    assertThat(repository.findLatestSummary("b1", "c1").orElseThrow().id()).isEqualTo("c2");
    assertThat(repository.findLatestSummary("b2", "c3")).isEmpty();
  }

  @Test
  void appendsMessagesAndReadsThemInOrder() {
    Instant start = Instant.parse("2026-11-25T02:00:00Z");
    Conversation conversation = Conversation.create("c1", "b1", null, start);
    repository.save(conversation);

    repository.append(Message.user("m1", "c1", "t1", "第一段", start));
    repository.append(Message.assistant("m2", "c1", "t1", "回应一", start.plusMillis(1)));
    repository.append(Message.user("m3", "c1", "t2", "第二段", start.plusSeconds(1)));

    assertThat(repository.listMessages("c1", 10))
        .extracting(Message::id)
        .containsExactly("m1", "m2", "m3");
  }

  @Test
  void countsAndFindsLastAssistantMessage() {
    Instant start = Instant.parse("2026-11-25T03:00:00Z");
    repository.save(Conversation.create("c1", "b1", null, start));
    repository.append(Message.user("m1", "c1", "t1", "第一段", start));
    repository.append(Message.assistant("m2", "c1", "t1", "回应一", start.plusMillis(1)));
    repository.append(Message.user("m3", "c1", "t2", "第二段", start.plusSeconds(1)));
    repository.append(Message.assistant("m4", "c1", "t2", "回应二", start.plusSeconds(2)));

    assertThat(repository.countAssistantMessages("c1")).isEqualTo(2);
    assertThat(repository.findLastAssistantMessage("c1").orElseThrow().id()).isEqualTo("m4");
  }

  @Test
  void readsAllUserMessagesInOrderWithoutPageLimitOrAssistantRows() {
    Instant start = Instant.parse("2026-11-25T04:00:00Z");
    repository.save(Conversation.create("c1", "b1", null, start));
    for (int i = 0; i < 101; i++) {
      repository.append(
          Message.user("u" + String.format("%03d", i), "c1", "t" + i, "原话" + i, start.plusSeconds(i * 2L)));
      repository.append(
          Message.assistant("a" + String.format("%03d", i), "c1", "t" + i, "追问" + i, start.plusSeconds(i * 2L + 1)));
    }

    assertThat(repository.listUserMessages("c1"))
        .hasSize(101)
        .allMatch(message -> message.role().name().equals("USER"))
        .extracting(Message::id)
        .first()
        .isEqualTo("u000");
    assertThat(repository.listUserMessages("c1").get(100).content()).isEqualTo("原话100");
  }
}
