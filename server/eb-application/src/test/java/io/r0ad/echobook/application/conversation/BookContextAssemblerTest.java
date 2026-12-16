package io.r0ad.echobook.application.conversation;

import static org.assertj.core.api.Assertions.assertThat;

import io.r0ad.echobook.application.memory.InMemoryMemoryRepository;
import io.r0ad.echobook.domain.memory.Memory;
import io.r0ad.echobook.domain.memory.MemoryStatus;
import io.r0ad.echobook.domain.memory.MemoryType;
import java.time.Instant;
import java.util.List;
import org.junit.jupiter.api.Test;

class BookContextAssemblerTest {

  private static final Instant T0 = Instant.parse("2026-12-01T00:00:00Z");

  @Test
  void onlyConfirmedMemoriesOfCurrentBookAreUsed() {
    InMemoryMemoryRepository repository = new InMemoryMemoryRepository();
    repository.save(confirmed("m-confirmed", "book-1", "story-a", MemoryType.PLACE, "城南电影院", T0));
    repository.save(candidate("m-pending", "book-1", "story-b", "pending 电影院", T0));
    repository.save(confirmed("m-dismissed", "book-1", "story-c", MemoryType.PLACE, " dismissed 电影院", T0)
        .withStatus(MemoryStatus.DISMISSED, T0.plusSeconds(10)));
    repository.save(confirmed("m-other-book", "book-2", "story-d", MemoryType.PLACE, "电影院", T0));

    List<Memory> selected = new BookContextAssembler(repository, 20).assemble("book-1", "说说电影院");

    assertThat(selected).extracting(Memory::id).containsExactly("m-confirmed");
  }

  @Test
  void relevantMemoriesRankBeforeNewerUnrelatedOnes() {
    InMemoryMemoryRepository repository = new InMemoryMemoryRepository();
    repository.save(
        confirmedWithQuote(
            "m-unrelated", "book-1", "story-1", MemoryType.PLACE, "家里种着梧桐树",
            "家里院子里种着梧桐树", T0.plusSeconds(100)));
    repository.save(confirmed("m-relevant", "book-1", "story-2", MemoryType.PLACE, "城南电影院", T0));

    List<Memory> selected = new BookContextAssembler(repository, 20).assemble("book-1", "后来我又去了城南电影院");

    assertThat(selected).extracting(Memory::id).containsExactly("m-relevant", "m-unrelated");
  }

  @Test
  void equalRelevanceFallsBackToUpdatedAtThenId() {
    InMemoryMemoryRepository repository = new InMemoryMemoryRepository();
    repository.save(confirmed("m-a", "book-1", "story-1", MemoryType.PERSON, "父亲", T0.plusSeconds(5)));
    repository.save(confirmed("m-b", "book-1", "story-2", MemoryType.PERSON, "父亲", T0.plusSeconds(10)));
    repository.save(confirmed("m-c", "book-1", "story-3", MemoryType.PERSON, "父亲", T0.plusSeconds(5)));

    List<Memory> selected = new BookContextAssembler(repository, 20).assemble("book-1", "");

    assertThat(selected).extracting(Memory::id).containsExactly("m-b", "m-a", "m-c");
  }

  @Test
  void selectionIsCappedAtTwenty() {
    InMemoryMemoryRepository repository = new InMemoryMemoryRepository();
    for (int i = 0; i < 25; i++) {
      repository.save(confirmed("m-" + i, "book-1", "story-" + i, MemoryType.PLACE, "地点" + i, T0.plusSeconds(i)));
    }

    List<Memory> selected = new BookContextAssembler(repository, 20).assemble("book-1", "地点");

    assertThat(selected).hasSize(20);
    assertThat(selected).extracting(Memory::id).doesNotHaveDuplicates();
  }

  @Test
  void formatsMemoryWithTypeValueStoryAndQuote() {
    Memory memory = confirmed("m-1", "book-1", "story-12", MemoryType.PLACE, "城南电影院", T0);

    assertThat(BookContextAssembler.format(memory))
        .isEqualTo("[地点] 城南电影院 — 出处：讲述 story-12「去城南电影院看电影」");
  }

  private static Memory confirmed(
      String id, String bookId, String storyId, MemoryType type, String value, Instant updatedAt) {
    return confirmedWithQuote(
        id, bookId, storyId, type, value, "去城南电影院看电影", updatedAt);
  }

  private static Memory confirmedWithQuote(
      String id,
      String bookId,
      String storyId,
      MemoryType type,
      String value,
      String quote,
      Instant updatedAt) {
    Memory base = Memory.candidate(id, bookId, storyId, type, value, quote, T0);
    return base.withStatus(MemoryStatus.CONFIRMED, updatedAt);
  }

  private static Memory candidate(
      String id, String bookId, String storyId, String value, Instant now) {
    return Memory.candidate(id, bookId, storyId, MemoryType.PLACE, value, "pending 电影院原文", now);
  }
}
