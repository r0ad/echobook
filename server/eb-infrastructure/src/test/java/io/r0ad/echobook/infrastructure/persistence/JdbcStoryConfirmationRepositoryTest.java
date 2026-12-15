package io.r0ad.echobook.infrastructure.persistence;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import io.r0ad.echobook.domain.draft.FinalSource;
import io.r0ad.echobook.domain.draft.StoryConfirmation;
import java.io.InputStream;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.dao.DataAccessException;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.jdbc.datasource.DriverManagerDataSource;

class JdbcStoryConfirmationRepositoryTest {

  private static final Instant NOW = Instant.parse("2026-12-15T03:00:00Z");

  private static JdbcClient jdbc;
  private static JdbcStoryConfirmationRepository repository;

  @BeforeAll
  static void migrateSchema() {
    DriverManagerDataSource dataSource = new DriverManagerDataSource();
    dataSource.setUrl(
        "jdbc:h2:mem:story_confirmation_repo;MODE=MySQL;DB_CLOSE_DELAY=-1;DATABASE_TO_LOWER=TRUE");
    dataSource.setUsername("sa");
    dataSource.setPassword("");
    Flyway.configure()
        .dataSource(dataSource)
        .locations("classpath:db/migration")
        .load()
        .migrate();
    jdbc = JdbcClient.create(dataSource);
    repository = new JdbcStoryConfirmationRepository(jdbc);
  }

  @BeforeEach
  void cleanTable() {
    jdbc.sql("DELETE FROM eb_story_confirmation").update();
  }

  @Test
  void v7MigrationCreatesTheConfirmationTable() throws Exception {
    try (InputStream migration =
        getClass().getClassLoader().getResourceAsStream("db/migration/V7__story_confirmation.sql")) {
      assertThat(migration).as("V7 migration resource").isNotNull();
    }
    assertThat(jdbc.sql("SELECT COUNT(*) FROM eb_story_confirmation").query(Integer.class).single())
        .isZero();
  }

  @Test
  void appendStoresAndFindsLatestForStory() {
    StoryConfirmation first = original("c1", "b1", "s1", 1, "u1", NOW);
    StoryConfirmation second = draft("c2", "b1", "s1", 2, "d1", "u2", NOW.plusSeconds(30));

    assertThat(repository.appendIfAbsent(first)).isTrue();
    assertThat(repository.appendIfAbsent(second)).isTrue();

    assertThat(repository.findLatestByStory("s1")).contains(second);
    assertThat(repository.findLatestByStory("missing")).isEmpty();
    assertThat(repository.findLatestByStory("s1").orElseThrow()).isEqualTo(second);
  }

  @Test
  void listsLatestPerStoryForOneBookOnlyInStoryOrder() {
    repository.appendIfAbsent(original("c1", "b1", "s1", 1, "u1", NOW));
    StoryConfirmation s1Latest = draft("c2", "b1", "s1", 2, "d1", "u2", NOW.plusSeconds(10));
    repository.appendIfAbsent(s1Latest);
    StoryConfirmation s2Only = draft("c3", "b1", "s2", 1, "d2", "u1", NOW.plusSeconds(20));
    repository.appendIfAbsent(s2Only);
    repository.appendIfAbsent(original("c4", "b2", "s4", 1, "u3", NOW.plusSeconds(30)));
    repository.appendIfAbsent(draft("c5", "b2", "s3", 2, "d3", "u3", NOW.plusSeconds(40)));

    List<StoryConfirmation> bookOne = repository.findLatestByBookId("b1");
    assertThat(bookOne).containsExactly(s1Latest, s2Only);
    assertThat(repository.findLatestByBookId("b2"))
        .extracting(StoryConfirmation::id)
        .containsExactly("c5", "c4");
    assertThat(repository.findLatestByBookId("b-missing")).isEmpty();
  }

  @Test
  void secondAppendForSameStoryAndRevisionReturnsFalseWithoutChangingOldRow() {
    StoryConfirmation existing = original("c1", "b1", "s1", 1, "u1", NOW);
    repository.appendIfAbsent(existing);

    StoryConfirmation duplicate = draft("c2", "b1", "s1", 1, "d1", "u2", NOW.plusSeconds(60));
    assertThat(repository.appendIfAbsent(duplicate)).isFalse();

    assertThat(repository.findLatestByStory("s1")).contains(existing);
    assertThat(jdbc.sql("SELECT COUNT(*) FROM eb_story_confirmation").query(Integer.class).single())
        .isEqualTo(1);
  }

  @Test
  void duplicatePrimaryKeyOnAnotherRevisionIsNotReportedAsRevisionConflict() {
    repository.appendIfAbsent(original("shared-id", "b1", "s1", 1, "u1", NOW));
    StoryConfirmation collidingId = original("shared-id", "b1", "s2", 1, "u1", NOW);

    assertThatThrownBy(() -> repository.appendIfAbsent(collidingId))
        .isInstanceOf(DataAccessException.class);
    assertThat(repository.findLatestByStory("s2")).isEmpty();
  }

  @Test
  void databaseCheckConstraintsRejectInvalidSourceAndDraftCombinations() {
    assertThatThrownBy(() -> rawInsert("bad1", "s1", 1, "BOGUS", null))
        .isInstanceOf(DataAccessException.class);
    assertThatThrownBy(() -> rawInsert("bad2", "s1", 1, "DRAFT", null))
        .isInstanceOf(DataAccessException.class);
    assertThatThrownBy(() -> rawInsert("bad3", "s1", 1, "ORIGINAL", "d1"))
        .isInstanceOf(DataAccessException.class);
    assertThatThrownBy(() -> rawInsert("bad4", "s1", 0, "ORIGINAL", null))
        .isInstanceOf(DataAccessException.class);
    assertThat(jdbc.sql("SELECT COUNT(*) FROM eb_story_confirmation").query(Integer.class).single())
        .isZero();
  }

  @Test
  void repositoryKeepsConfirmationTimestampsAsInstants() {
    Instant precise = Instant.parse("2026-12-15T03:04:05.123Z");
    StoryConfirmation confirmation = draft("c1", "b1", "s1", 1, "d1", "u1", precise);
    repository.appendIfAbsent(confirmation);

    Optional<StoryConfirmation> found = repository.findLatestByStory("s1");
    assertThat(found).contains(confirmation);
    assertThat(found.orElseThrow().confirmedAt()).isEqualTo(precise);
  }

  private static void rawInsert(
      String id, String storyId, int revision, String source, String draftId) {
    jdbc.sql(
            """
            INSERT INTO eb_story_confirmation
              (id, book_id, story_id, revision, source, draft_id, confirmed_by, confirmed_at)
            VALUES (:id, 'b1', :storyId, :revision, :source, :draftId, 'u1', :confirmedAt)
            """)
        .param("id", id)
        .param("storyId", storyId)
        .param("revision", revision)
        .param("source", source)
        .param("draftId", draftId)
        .param("confirmedAt", Timestamp.from(NOW))
        .update();
  }

  private static StoryConfirmation original(
      String id, String bookId, String storyId, int revision, String by, Instant at) {
    return new StoryConfirmation(
        id, bookId, storyId, revision, FinalSource.ORIGINAL, null, by, at);
  }

  private static StoryConfirmation draft(
      String id,
      String bookId,
      String storyId,
      int revision,
      String draftId,
      String by,
      Instant at) {
    return new StoryConfirmation(
        id, bookId, storyId, revision, FinalSource.DRAFT, draftId, by, at);
  }
}
