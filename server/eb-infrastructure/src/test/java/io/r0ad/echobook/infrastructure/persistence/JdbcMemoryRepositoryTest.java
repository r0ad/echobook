package io.r0ad.echobook.infrastructure.persistence;

import static org.assertj.core.api.Assertions.assertThat;

import io.r0ad.echobook.domain.memory.Memory;
import io.r0ad.echobook.domain.memory.MemoryStatus;
import io.r0ad.echobook.domain.memory.MemoryType;
import java.time.Instant;
import java.util.List;
import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.jdbc.datasource.DriverManagerDataSource;

class JdbcMemoryRepositoryTest {

  private static final Instant NOW = Instant.parse("2026-11-25T04:00:00Z");

  private static JdbcClient jdbc;
  private static JdbcMemoryRepository repository;

  @BeforeAll
  static void migrateSchema() {
    DriverManagerDataSource dataSource = new DriverManagerDataSource();
    dataSource.setUrl("jdbc:h2:mem:memory_repo;MODE=MySQL;DB_CLOSE_DELAY=-1;DATABASE_TO_LOWER=TRUE");
    dataSource.setUsername("sa");
    dataSource.setPassword("");
    Flyway.configure().dataSource(dataSource).locations("classpath:db/migration").load().migrate();
    jdbc = JdbcClient.create(dataSource);
    repository = new JdbcMemoryRepository(jdbc);
  }

  @BeforeEach
  void cleanTables() {
    jdbc.sql("DELETE FROM eb_memory").update();
  }

  @Test
  void savesAndFindsBySource() {
    Memory memory = memory("m1", "b1", "s1", MemoryType.PLACE, "城南电影院", MemoryStatus.PENDING);

    repository.save(memory);

    assertThat(repository.findById("m1")).contains(memory);
    assertThat(repository.findBySource("s1", MemoryType.PLACE, "城南电影院")).contains(memory);
    assertThat(repository.findBySource("s1", MemoryType.PERSON, "城南电影院")).isEmpty();
  }

  @Test
  void listsByBookAndStatuses() {
    repository.save(memory("m1", "b1", "s1", MemoryType.PLACE, "城南电影院", MemoryStatus.PENDING));
    repository.save(memory("m2", "b1", "s1", MemoryType.PERSON, "父亲", MemoryStatus.CONFIRMED));
    repository.save(memory("m3", "b1", "s1", MemoryType.PERSON, "母亲", MemoryStatus.DISMISSED));
    repository.save(memory("m4", "b2", "s2", MemoryType.PLACE, "城北公园", MemoryStatus.PENDING));

    assertThat(repository.listByBook("b1", List.of(MemoryStatus.PENDING, MemoryStatus.CONFIRMED)))
        .extracting(Memory::id)
        .containsExactly("m1", "m2");
    assertThat(repository.listByBook("b1", List.of(MemoryStatus.DISMISSED)))
        .extracting(Memory::id)
        .containsExactly("m3");
  }

  @Test
  void updatingStatusDoesNotDuplicateRow() {
    Memory memory = memory("m1", "b1", "s1", MemoryType.PLACE, "城南电影院", MemoryStatus.PENDING);
    repository.save(memory);

    repository.save(memory.withStatus(MemoryStatus.CONFIRMED, NOW.plusSeconds(10)));

    assertThat(repository.findById("m1").orElseThrow().status())
        .isEqualTo(MemoryStatus.CONFIRMED);
    assertThat(repository.listByStory("s1")).hasSize(1);
  }

  private static Memory memory(
      String id,
      String bookId,
      String storyId,
      MemoryType type,
      String value,
      MemoryStatus status) {
    Memory candidate = Memory.candidate(id, bookId, storyId, type, value, "quote-" + value, NOW);
    return status == MemoryStatus.PENDING ? candidate : candidate.withStatus(status, NOW);
  }
}
