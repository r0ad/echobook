package io.r0ad.echobook.domain.draft;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.Test;

class StoryConfirmationTest {

  private static final Instant NOW = Instant.parse("2026-12-15T03:00:00Z");

  @Test
  void draftConfirmationNeedsDraftIdAndPositiveRevision() {
    StoryConfirmation confirmation =
        new StoryConfirmation("c1", "b1", "s1", 1, FinalSource.DRAFT, "d1", "u1", NOW);

    assertThat(confirmation.source()).isEqualTo(FinalSource.DRAFT);
    assertThat(confirmation.draftId()).isEqualTo("d1");
    assertThatThrownBy(
            () -> new StoryConfirmation("c1", "b1", "s1", 1, FinalSource.DRAFT, null, "u1", NOW))
        .isInstanceOf(IllegalArgumentException.class);
    assertThatThrownBy(
            () -> new StoryConfirmation("c1", "b1", "s1", 1, FinalSource.DRAFT, " ", "u1", NOW))
        .isInstanceOf(IllegalArgumentException.class);
    assertThatThrownBy(
            () -> new StoryConfirmation("c1", "b1", "s1", 0, FinalSource.DRAFT, "d1", "u1", NOW))
        .isInstanceOf(IllegalArgumentException.class);
    assertThatThrownBy(
            () -> new StoryConfirmation("c1", "b1", "s1", -1, FinalSource.DRAFT, "d1", "u1", NOW))
        .isInstanceOf(IllegalArgumentException.class);
  }

  @Test
  void originalConfirmationRejectsDraftId() {
    StoryConfirmation confirmation =
        new StoryConfirmation("c2", "b1", "s1", 2, FinalSource.ORIGINAL, null, "u1", NOW);

    assertThat(confirmation.draftId()).isNull();
    assertThatThrownBy(
            () -> new StoryConfirmation("c2", "b1", "s1", 2, FinalSource.ORIGINAL, "d1", "u1", NOW))
        .isInstanceOf(IllegalArgumentException.class);
  }

  @Test
  void confirmationRequiresSourceOwnerAndTime() {
    assertThatThrownBy(
            () -> new StoryConfirmation("c1", "b1", "s1", 1, null, "d1", "u1", NOW))
        .isInstanceOf(NullPointerException.class);
    assertThatThrownBy(
            () -> new StoryConfirmation("c1", "b1", "s1", 1, FinalSource.ORIGINAL, null, " ", NOW))
        .isInstanceOf(IllegalArgumentException.class);
    assertThatThrownBy(
            () -> new StoryConfirmation("c1", "b1", "s1", 1, FinalSource.ORIGINAL, null, "u1", null))
        .isInstanceOf(NullPointerException.class);
  }

  @Test
  void finalStatusRepresentsUnconfirmedConfirmedAndUnavailableSelections() {
    FinalStatus unconfirmed = FinalStatus.unconfirmed("s1");
    assertThat(unconfirmed.confirmed()).isFalse();
    assertThat(unconfirmed.source()).isNull();
    assertThat(unconfirmed.draftId()).isNull();
    assertThat(unconfirmed.draftVersion()).isNull();
    assertThat(unconfirmed.revision()).isZero();
    assertThat(unconfirmed.confirmedBy()).isNull();
    assertThat(unconfirmed.confirmedAt()).isNull();

    FinalStatus original =
        new FinalStatus("s1", true, FinalSource.ORIGINAL, null, null, 3, "u1", NOW);
    assertThat(original.source()).isEqualTo(FinalSource.ORIGINAL);
    assertThat(original.draftVersion()).isNull();

    FinalStatus draft = new FinalStatus("s1", true, FinalSource.DRAFT, "d1", 2, 4, "u1", NOW);
    assertThat(draft.draftVersion()).isEqualTo(2);
    assertThat(draft.revision()).isEqualTo(4);

    FinalStatus unavailable = new FinalStatus("s1", false, FinalSource.DRAFT, "d1", null, 5, "u1", NOW);
    assertThat(unavailable.confirmed()).isFalse();
    assertThat(unavailable.source()).isEqualTo(FinalSource.DRAFT);
    assertThat(unavailable.draftId()).isEqualTo("d1");
    assertThat(unavailable.revision()).isEqualTo(5);
    assertThat(unavailable.confirmedBy()).isEqualTo("u1");
    assertThat(unavailable.confirmedAt()).isEqualTo(NOW);
  }

  @Test
  void finalStatusRejectsInconsistentFields() {
    assertThatThrownBy(
            () -> new FinalStatus("s1", true, FinalSource.ORIGINAL, "d1", null, 1, "u1", NOW))
        .isInstanceOf(IllegalArgumentException.class);
    assertThatThrownBy(
            () -> new FinalStatus("s1", true, FinalSource.ORIGINAL, null, 1, 1, "u1", NOW))
        .isInstanceOf(IllegalArgumentException.class);
    assertThatThrownBy(
            () -> new FinalStatus("s1", true, FinalSource.DRAFT, "d1", null, 1, "u1", NOW))
        .isInstanceOf(IllegalArgumentException.class);
    assertThatThrownBy(
            () -> new FinalStatus("s1", true, FinalSource.DRAFT, null, 2, 1, "u1", NOW))
        .isInstanceOf(IllegalArgumentException.class);
    assertThatThrownBy(
            () -> new FinalStatus("s1", false, null, null, null, 1, null, null))
        .isInstanceOf(IllegalArgumentException.class);
    assertThatThrownBy(
            () -> new FinalStatus("s1", true, FinalSource.ORIGINAL, null, null, 0, "u1", NOW))
        .isInstanceOf(IllegalArgumentException.class);
    assertThatThrownBy(
            () -> new FinalStatus("s1", false, FinalSource.DRAFT, "d1", 2, 1, "u1", NOW))
        .isInstanceOf(IllegalArgumentException.class);
    assertThatThrownBy(
            () -> new FinalStatus("s1", false, FinalSource.ORIGINAL, null, null, 0, null, null))
        .isInstanceOf(IllegalArgumentException.class);
    assertThatThrownBy(
            () -> new FinalStatus("s1", true, FinalSource.ORIGINAL, null, null, 1, "u1", null))
        .isInstanceOf(IllegalArgumentException.class);
  }

  @Test
  void repositoryPortExposesLatestPerStoryAndPerBookList() {
    StoryConfirmationRepository repository =
        new StoryConfirmationRepository() {
          @Override
          public Optional<StoryConfirmation> findLatestByStory(String storyId) {
            return Optional.empty();
          }

          @Override
          public List<StoryConfirmation> findLatestByBookId(String bookId) {
            return List.of();
          }

          @Override
          public boolean appendIfAbsent(StoryConfirmation confirmation) {
            return false;
          }
        };

    assertThat(repository.findLatestByStory("s1")).isEmpty();
    assertThat(repository.findLatestByBookId("b1")).isEmpty();
    assertThat(repository.appendIfAbsent(new StoryConfirmation(
            "c1", "b1", "s1", 1, FinalSource.ORIGINAL, null, "u1", NOW)))
        .isFalse();
  }
}
