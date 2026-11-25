package io.r0ad.echobook.infrastructure.persistence;

import static org.assertj.core.api.Assertions.assertThat;

import io.r0ad.echobook.domain.draft.Draft;
import io.r0ad.echobook.domain.draft.DraftParagraph;
import io.r0ad.echobook.domain.draft.DraftStatus;
import io.r0ad.echobook.domain.draft.DraftWithParagraphs;
import java.time.Instant;
import java.util.List;
import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.jdbc.datasource.DriverManagerDataSource;

class JdbcDraftRepositoryTest {

  private static final Instant NOW = Instant.parse("2026-11-25T05:00:00Z");

  private static JdbcClient jdbc;
  private static JdbcDraftRepository repository;

  @BeforeAll
  static void migrateSchema() {
    DriverManagerDataSource dataSource = new DriverManagerDataSource();
    dataSource.setUrl("jdbc:h2:mem:draft_repo;MODE=MySQL;DB_CLOSE_DELAY=-1;DATABASE_TO_LOWER=TRUE");
    dataSource.setUsername("sa");
    dataSource.setPassword("");
    Flyway.configure().dataSource(dataSource).locations("classpath:db/migration").load().migrate();
    jdbc = JdbcClient.create(dataSource);
    repository = new JdbcDraftRepository(jdbc);
  }

  @BeforeEach
  void cleanTables() {
    jdbc.sql("DELETE FROM eb_draft_paragraph").update();
    jdbc.sql("DELETE FROM eb_draft").update();
  }

  @Test
  void savesDraftWithParagraphsAndFindsIt() {
    Draft draft = draft("d1", "s1", 1, "父亲带我去城南电影院");
    List<DraftParagraph> paragraphs =
        List.of(
            paragraph("p1", "d1", 1, "小时候，跟着父亲去城南电影院。", "跟着父亲去城南电影院"),
            paragraph("p2", "d1", 2, "那天下着小雨。[待确认]", "那天下着小雨"));

    repository.save(draft, paragraphs);

    DraftWithParagraphs found = repository.findById("d1").orElseThrow();
    assertThat(found.draft()).isEqualTo(draft);
    assertThat(found.paragraphs()).extracting(DraftParagraph::id).containsExactly("p1", "p2");
    assertThat(found.paragraphs().get(0).sourceQuote()).isEqualTo("跟着父亲去城南电影院");
    assertThat(found.paragraphs().get(1).needsConfirmation()).isTrue();
  }

  @Test
  void listsVersionsNewestFirstAndComputesNextVersion() {
    repository.save(draft("d1", "s1", 1, "第一版"), List.of());
    repository.save(draft("d2", "s1", 2, "第二版"), List.of());

    assertThat(repository.listByStory("s1").stream().map(Draft::version).toList())
        .containsExactly(2, 1);
    assertThat(repository.nextVersion("s1")).isEqualTo(3);
    assertThat(repository.nextVersion("s-missing")).isEqualTo(1);
  }

  private static Draft draft(String id, String storyId, int version, String title) {
    return new Draft(id, "b1", storyId, version, title, DraftStatus.DRAFT, "stub", NOW);
  }

  private static DraftParagraph paragraph(
      String id, String draftId, int orderNo, String text, String quote) {
    return DraftParagraph.of(
        id, draftId, orderNo, text, quote, text.endsWith(DraftParagraph.CONFIRMATION_MARK), NOW);
  }
}
