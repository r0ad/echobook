package io.r0ad.echobook.infrastructure.persistence;

import static org.assertj.core.api.Assertions.assertThat;

import io.r0ad.echobook.domain.outline.Outline;
import io.r0ad.echobook.domain.outline.OutlineNode;
import io.r0ad.echobook.domain.outline.OutlineTheme;
import java.time.Instant;
import java.util.List;
import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.jdbc.datasource.DriverManagerDataSource;

class JdbcOutlineRepositoryTest {

  private static final Instant NOW = Instant.parse("2026-11-25T06:00:00Z");

  private static JdbcClient jdbc;
  private static JdbcOutlineRepository repository;

  @BeforeAll
  static void migrateSchema() {
    DriverManagerDataSource dataSource = new DriverManagerDataSource();
    dataSource.setUrl("jdbc:h2:mem:outline_repo;MODE=MySQL;DB_CLOSE_DELAY=-1;DATABASE_TO_LOWER=TRUE");
    dataSource.setUsername("sa");
    dataSource.setPassword("");
    Flyway.configure().dataSource(dataSource).locations("classpath:db/migration").load().migrate();
    jdbc = JdbcClient.create(dataSource);
    repository = new JdbcOutlineRepository(jdbc);
  }

  @BeforeEach
  void cleanTables() {
    jdbc.sql("DELETE FROM eb_outline_node").update();
    jdbc.sql("DELETE FROM eb_outline_version").update();
  }

  @Test
  void savesAndReadsVersion() {
    repository.save(outline(1));

    Outline loaded = repository.find("b1", 1).orElseThrow();

    assertThat(loaded.version()).isEqualTo(1);
    assertThat(loaded.chapters()).extracting(OutlineNode::theme)
        .containsExactly(OutlineTheme.CHILDHOOD, OutlineTheme.CAREER);
    assertThat(loaded.storyIds()).containsExactly("s1", "s2");
  }

  @Test
  void findLatestReturnsHighestVersion() {
    repository.save(outline(1));
    repository.save(outline(2));

    assertThat(repository.findLatest("b1").orElseThrow().version()).isEqualTo(2);
    assertThat(repository.nextVersion("b1")).isEqualTo(3);
  }

  @Test
  void versionsAreIsolated() {
    Outline v1 = outline(1);
    Outline v2 = new Outline("b1", 2, List.of(), NOW.plusSeconds(60));
    repository.save(v1);
    repository.save(v2);

    assertThat(repository.find("b1", 1).orElseThrow().storyIds()).containsExactly("s1", "s2");
    assertThat(repository.find("b1", 2).orElseThrow().storyIds()).isEmpty();
    assertThat(repository.nextVersion("other")).isEqualTo(1);
  }

  private Outline outline(int version) {
    OutlineNode childhood = OutlineNode.chapter("b1", version, OutlineTheme.CHILDHOOD, 1, NOW);
    OutlineNode career = OutlineNode.chapter("b1", version, OutlineTheme.CAREER, 2, NOW);
    return new Outline("b1", version, List.of(
        childhood,
        OutlineNode.story("b1", version, childhood.id(), "s1", 1, NOW),
        career,
        OutlineNode.story("b1", version, career.id(), "s2", 2, NOW)), NOW);
  }
}
