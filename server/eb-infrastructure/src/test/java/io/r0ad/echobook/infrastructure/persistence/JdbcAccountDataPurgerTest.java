package io.r0ad.echobook.infrastructure.persistence;

import static org.assertj.core.api.Assertions.assertThat;

import java.sql.Timestamp;
import java.time.Instant;
import java.util.List;
import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.jdbc.datasource.DriverManagerDataSource;

class JdbcAccountDataPurgerTest {

  private static final Instant T = Instant.parse("2026-12-01T00:00:00Z");
  private static final Timestamp TS = Timestamp.from(T);
  private static JdbcClient jdbc;

  @BeforeAll
  static void migrateSchema() {
    DriverManagerDataSource dataSource = new DriverManagerDataSource();
    dataSource.setUrl("jdbc:h2:mem:account_purger;MODE=MySQL;DB_CLOSE_DELAY=-1;DATABASE_TO_LOWER=TRUE");
    dataSource.setUsername("sa");
    dataSource.setPassword("");
    Flyway.configure().dataSource(dataSource).locations("classpath:db/migration").load().migrate();
    jdbc = JdbcClient.create(dataSource);
  }

  @BeforeEach
  void setUp() {
    for (String table : List.of("eb_message", "eb_conversation", "eb_draft_paragraph", "eb_draft",
        "eb_memory", "eb_story_confirmation", "eb_outline_node", "eb_outline_version", "eb_story",
        "eb_asset", "eb_book_member", "eb_book", "eb_user")) {
      jdbc.sql("DELETE FROM " + table).update();
    }
    seed();
  }

  @Test
  void purgesOwnedBooksAndPersonalContributionsButKeepsOtherUsersData() {
    List<String> keys = new JdbcAccountDataPurger(jdbc).purge("u1");

    assertThat(keys).containsExactlyInAnyOrder("b1/a1.jpg", "b2/a2.jpg");
    assertThat(strings("SELECT id FROM eb_user ORDER BY id")).containsExactly("u2", "u3");
    assertThat(strings("SELECT id FROM eb_book ORDER BY id")).containsExactly("b2", "b3");
    assertThat(strings("SELECT book_id || ':' || user_id FROM eb_book_member ORDER BY book_id, user_id"))
        .containsExactly("b2:u3", "b3:u2");
    assertThat(strings("SELECT id FROM eb_story ORDER BY id")).containsExactly("s4", "s5");
    assertThat(strings("SELECT id FROM eb_asset ORDER BY id")).containsExactly("a3", "a4");
    assertThat(strings("SELECT id FROM eb_conversation ORDER BY id")).containsExactly("c3");
    assertThat(strings("SELECT id FROM eb_message ORDER BY id")).containsExactly("msg3");
    assertThat(strings("SELECT id FROM eb_memory ORDER BY id")).containsExactly("m4", "m5");
    assertThat(strings("SELECT id FROM eb_draft ORDER BY id")).containsExactly("d3", "d4");
    assertThat(strings("SELECT id FROM eb_draft_paragraph ORDER BY id")).containsExactly("p3", "p4");
    assertThat(strings("SELECT id FROM eb_story_confirmation ORDER BY id")).containsExactly("c5", "c6");
    assertThat(strings("SELECT book_id FROM eb_outline_version ORDER BY book_id")).containsExactly("b2", "b3");
    assertThat(strings("SELECT id FROM eb_outline_node ORDER BY id")).containsExactly("n2", "n3");
  }

  @Test
  void purgingUnknownAccountChangesNothing() {
    assertThat(new JdbcAccountDataPurger(jdbc).purge("missing")).isEmpty();
    assertThat(count("eb_user")).isEqualTo(3);
    assertThat(count("eb_book")).isEqualTo(3);
    assertThat(count("eb_story")).isEqualTo(5);
  }

  private static long count(String table) {
    return jdbc.sql("SELECT COUNT(*) FROM " + table).query(Long.class).single();
  }

  private static List<String> strings(String sql) {
    return jdbc.sql(sql).query(String.class).list();
  }

  private static void seed() {
    sql("INSERT INTO eb_user (id,email,display_name,created_at,status) VALUES (?,?,?,?,?)",
        "u1", "u1@test.local", "待清理", TS, 3);
    sql("INSERT INTO eb_user (id,email,display_name,created_at,status) VALUES (?,?,?,?,?)",
        "u2", "u2@test.local", "其他用户", TS, 1);
    sql("INSERT INTO eb_user (id,email,display_name,created_at,status) VALUES (?,?,?,?,?)",
        "u3", "u3@test.local", "协作者", TS, 1);
    book("b1", "u1");
    book("b2", "u3");
    book("b3", "u2");
    member("b1", "u1", "OWNER");
    member("b2", "u3", "OWNER");
    member("b2", "u1", "COLLABORATOR");
    member("b3", "u2", "OWNER");
    story("s1", "b1", "u1");
    story("s2", "b1", "u3");
    story("s3", "b2", "u1");
    story("s4", "b2", "u3");
    story("s5", "b3", "u2");
    asset("a1", "b1", "u3", "b1/a1.jpg");
    asset("a2", "b2", "u1", "b2/a2.jpg");
    asset("a3", "b2", "u3", "b2/a3.jpg");
    asset("a4", "b3", "u2", "b3/a4.jpg");
    conversation("c1", "b1", "u2", "msg1");
    conversation("c2", "b2", "u1", "msg2");
    conversation("c3", "b2", "u3", "msg3");
    memory("m1", "b1", "s1");
    memory("m2", "b1", "s2");
    memory("m3", "b2", "s3");
    memory("m4", "b2", "s4");
    memory("m5", "b3", "s5");
    draft("d1", "b1", "s1", "p1");
    draft("d2", "b2", "s3", "p2");
    draft("d3", "b2", "s4", "p3");
    draft("d4", "b3", "s5", "p4");
    confirmation("c1", "b1", "s1", 1, "u3");
    confirmation("c2", "b1", "s2", 1, "u1");
    confirmation("c3", "b2", "s3", 1, "u3");
    confirmation("c4", "b2", "s4", 1, "u1");
    confirmation("c5", "b2", "s4", 2, "u3");
    confirmation("c6", "b3", "s5", 1, "u3");
    outline("b1", "n1", null);
    outline("b2", "n2", "s4");
    outline("b3", "n3", "s5");
  }

  private static void book(String id, String owner) {
    sql("INSERT INTO eb_book (id,title,owner_id,status,created_at,updated_at) VALUES (?,?,?,?,?,?)",
        id, id, owner, "DRAFTING", TS, TS);
  }
  private static void member(String book, String user, String role) {
    sql("INSERT INTO eb_book_member (book_id,user_id,role,created_at) VALUES (?,?,?,?)", book, user, role, TS);
  }
  private static void story(String id, String book, String author) {
    sql("INSERT INTO eb_story (id,book_id,author_id,content,status,word_count,created_at,updated_at) VALUES (?,?,?,?,?,?,?,?)",
        id, book, author, "讲述", "CONFIRMED", 2, TS, TS);
  }
  private static void asset(String id, String book, String uploader, String key) {
    sql("INSERT INTO eb_asset (id,book_id,uploader_id,filename,mime,size_bytes,sha256,storage_key,created_at) VALUES (?,?,?,?,?,?,?,?,?)",
        id, book, uploader, id + ".jpg", "image/jpeg", 1L, "hash", key, TS);
  }
  private static void conversation(String id, String book, String storyteller, String messageId) {
    sql("INSERT INTO eb_conversation (id,book_id,storyteller_id,state,created_at,updated_at) VALUES (?,?,?,?,?,?)",
        id, book, storyteller, "OPEN", TS, TS);
    sql("INSERT INTO eb_message (id,conversation_id,turn_id,role,content,created_at) VALUES (?,?,?,?,?,?)",
        messageId, id, "turn-" + id, "USER", "消息", TS);
  }
  private static void memory(String id, String book, String story) {
    sql("INSERT INTO eb_memory (id,book_id,story_id,type,memory_value,normalized_value,quote,status,created_at,updated_at) VALUES (?,?,?,?,?,?,?,?,?,?)",
        id, book, story, "EVENT", "记忆", id, "原话", "CONFIRMED", TS, TS);
  }
  private static void draft(String id, String book, String story, String paragraphId) {
    sql("INSERT INTO eb_draft (id,book_id,story_id,version,title,status,generated_by,created_at) VALUES (?,?,?,?,?,?,?,?)",
        id, book, story, 1, "成稿", "GENERATED", "STUB", TS);
    sql("INSERT INTO eb_draft_paragraph (id,draft_id,order_no,paragraph_text,source_quote,needs_confirmation,created_at) VALUES (?,?,?,?,?,?,?)",
        paragraphId, id, 1, "正文", "原话", false, TS);
  }
  private static void confirmation(String id, String book, String story, int rev, String by) {
    sql("INSERT INTO eb_story_confirmation (id,book_id,story_id,revision,source,draft_id,confirmed_by,confirmed_at) VALUES (?,?,?,?,?,?,?,?)",
        id, book, story, rev, "ORIGINAL", null, by, TS);
  }
  private static void outline(String book, String nodeId, String story) {
    sql("INSERT INTO eb_outline_version (book_id,version,created_at) VALUES (?,?,?)", book, 1, TS);
    sql("INSERT INTO eb_outline_node (id,book_id,version,node_type,story_id,order_no,created_at) VALUES (?,?,?,?,?,?,?)",
        nodeId, book, 1, "STORY", story, 1, TS);
  }
  private static void sql(String statement, Object... args) {
    jdbc.sql(statement).params(args).update();
  }
}
