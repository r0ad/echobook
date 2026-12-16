package io.r0ad.echobook.infrastructure.persistence;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import io.r0ad.echobook.domain.draft.Draft;
import io.r0ad.echobook.domain.draft.DraftFact;
import io.r0ad.echobook.domain.draft.DraftParagraph;
import io.r0ad.echobook.domain.draft.DraftRepository;
import io.r0ad.echobook.domain.draft.DraftStatus;
import io.r0ad.echobook.domain.draft.DraftWithParagraphs;
import io.r0ad.echobook.domain.draft.FactResolution;
import io.r0ad.echobook.domain.draft.FactStatus;
import io.r0ad.echobook.domain.draft.FactType;
import io.r0ad.echobook.domain.draft.VerificationStatus;
import java.time.Instant;
import java.util.List;
import javax.sql.DataSource;
import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.context.annotation.AnnotationConfigApplicationContext;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.dao.DataAccessException;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.jdbc.datasource.DataSourceTransactionManager;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.annotation.EnableTransactionManagement;

class JdbcDraftRepositoryTest {

  private static final Instant NOW = Instant.parse("2026-11-25T05:00:00Z");

  private static JdbcClient jdbc;
  private static JdbcDraftRepository repository;
  private static AnnotationConfigApplicationContext transactionContext;
  private static DraftRepository transactionalRepository;
  private static DriverManagerDataSource dataSource;

  @BeforeAll
  static void migrateSchema() {
    dataSource = new DriverManagerDataSource();
    dataSource.setUrl("jdbc:h2:mem:draft_repo;MODE=MySQL;DB_CLOSE_DELAY=-1;DATABASE_TO_LOWER=TRUE");
    dataSource.setUsername("sa");
    dataSource.setPassword("");
    Flyway.configure().dataSource(dataSource).locations("classpath:db/migration").load().migrate();
    jdbc = JdbcClient.create(dataSource);
    repository = new JdbcDraftRepository(jdbc);
    transactionContext = new AnnotationConfigApplicationContext(TransactionConfig.class);
    transactionalRepository = transactionContext.getBean(DraftRepository.class);
  }

  @AfterAll
  static void closeTransactionContext() {
    if (transactionContext != null) {
      transactionContext.close();
    }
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

  @Test
  void trySaveReturnsTrueWhenStoryVersionIsFree() {
    Draft draft = draft("d1", "s1", 1, "第一版");

    assertThat(
            transactionalRepository.trySave(
                draft, List.of(paragraph("p1", "d1", 1, "旧内容", "旧内容"))))
        .isTrue();
    assertThat(repository.findById("d1")).isPresent();
  }

  @Test
  void trySaveReturnsFalseOnStoryVersionConflictAndLeavesOldDraftUntouched() {
    repository.save(
        draft("d1", "s1", 1, "旧版"), List.of(paragraph("p1", "d1", 1, "旧内容", "旧内容")));

    assertThat(
            transactionalRepository.trySave(
                draft("d2", "s1", 1, "冲突版"),
                List.of(paragraph("p2", "d2", 1, "新内容", "新内容"))))
        .isFalse();

    assertThat(repository.findById("d2")).isEmpty();
    assertThat(repository.listByStory("s1")).hasSize(1);
    assertThat(countParagraphs("d2")).isZero();
    assertThat(transactionalRepository.trySave(draft("d2", "s1", 2, "第二版"), List.of()))
        .isTrue();
  }

  @Test
  void trySaveRollsBackDraftWhenAParagraphInsertFails() {
    Draft draft = draft("d-tx", "s-tx", 1, "回滚测试");
    DraftParagraph repeated = paragraph("p-same", "d-tx", 1, "第一段", "第一段");

    assertThatThrownBy(() -> transactionalRepository.trySave(draft, List.of(repeated, repeated)))
        .isInstanceOf(DataAccessException.class);

    assertThat(repository.findById("d-tx")).isEmpty();
    assertThat(countParagraphs("d-tx")).isZero();
  }

  @Test
  void savesAndReadsFactsWithVerificationAndResolutionState() {
    DraftFact fact =
        new DraftFact(
            "f1",
            "d1",
            "p1",
            1,
            FactType.NUMBER,
            "两个",
            FactStatus.SUPPORTED,
            "父亲买了两个肉包子。",
            FactResolution.CONFIRMED,
            "u1",
            NOW);
    DraftParagraph withFact =
        DraftParagraph.of(
            "p1",
            "d1",
            1,
            "父亲买了两个肉包子。",
            "父亲买了两个肉包子。",
            false,
            NOW,
            VerificationStatus.VERIFIED,
            List.of(fact));
    repository.save(draft("d1", "s1", 1, "父亲买包子"), List.of(withFact));

    DraftParagraph found = repository.findById("d1").orElseThrow().paragraphs().get(0);

    assertThat(found.verificationStatus()).isEqualTo(VerificationStatus.VERIFIED);
    assertThat(found.facts()).containsExactly(fact);
    assertThat(repository.findById("d1").orElseThrow().pendingFacts()).isZero();
    assertThat(repository.findById("d1").orElseThrow().checkedFacts()).isEqualTo(1);
  }

  private static int countParagraphs(String draftId) {
    return jdbc.sql("SELECT COUNT(*) FROM eb_draft_paragraph WHERE draft_id = :id")
        .param("id", draftId)
        .query(Integer.class)
        .single();
  }

  private static Draft draft(String id, String storyId, int version, String title) {
    return new Draft(id, "b1", storyId, version, title, DraftStatus.DRAFT, "stub", NOW);
  }

  private static DraftParagraph paragraph(
      String id, String draftId, int orderNo, String text, String quote) {
    return DraftParagraph.of(
        id, draftId, orderNo, text, quote, text.endsWith(DraftParagraph.CONFIRMATION_MARK), NOW);
  }

  @Configuration
  @EnableTransactionManagement
  static class TransactionConfig {

    @Bean
    DataSource dataSource() {
      return dataSource;
    }

    @Bean
    JdbcClient jdbcClient(DataSource source) {
      return JdbcClient.create(source);
    }

    @Bean
    PlatformTransactionManager transactionManager(DataSource source) {
      return new DataSourceTransactionManager(source);
    }

    @Bean
    JdbcDraftRepository draftRepository(JdbcClient client) {
      return new JdbcDraftRepository(client);
    }
  }
}
