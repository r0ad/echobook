package io.r0ad.echobook.application.guest;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import io.r0ad.echobook.application.book.InMemoryBookRepository;
import io.r0ad.echobook.application.story.InMemoryStoryRepository;
import io.r0ad.echobook.common.BusinessException;
import io.r0ad.echobook.common.ErrorCode;
import io.r0ad.echobook.domain.book.Book;
import io.r0ad.echobook.domain.book.BookMember;
import io.r0ad.echobook.domain.book.MemberRole;
import io.r0ad.echobook.domain.guest.GuestCaptureInvite;
import io.r0ad.echobook.domain.guest.GuestCaptureInviteRepository;
import io.r0ad.echobook.domain.guest.GuestCaptureInviteSummary;
import io.r0ad.echobook.domain.story.Story;
import io.r0ad.echobook.domain.story.StoryStatus;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Comparator;
import java.util.HashSet;
import java.util.Set;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class GuestCaptureServiceTest {

  private static final Instant NOW = Instant.parse("2026-12-16T08:00:00Z");
  private InMemoryBookRepository books;
  private InMemoryStoryRepository stories;
  private MemoryInvites invites;
  private GuestCaptureService service;
  private Book book;

  @BeforeEach
  void setUp() {
    books = new InMemoryBookRepository();
    stories = new InMemoryStoryRepository();
    invites = new MemoryInvites();
    service = new GuestCaptureService(books, invites, stories, clockAt(NOW));
    book = books.seed("爸爸的往事", "owner");
  }

  @Test
  void ownerCreatesOpaqueThirtyDayInviteAndOnlyDigestIsStored() {
    GuestCaptureService.CreatedInvite created = service.create(book.id(), "owner");

    assertThat(created.token()).hasSize(43).doesNotContain("=", "+", "/");
    assertThat(created.expiresAt()).isEqualTo(NOW.plus(Duration.ofDays(30)));
    GuestCaptureInvite stored = invites.invites.values().iterator().next();
    assertThat(stored.tokenHash()).hasSize(64).isNotEqualTo(created.token());
    assertThat(stored.createdBy()).isEqualTo("owner");
    assertThat(invites.findByTokenHash(created.token())).isEmpty();
    assertThat(service.resolve(created.token()).bookTitle()).isEqualTo("爸爸的往事");
  }

  @Test
  void onlyOwnerCanCreateInvite() {
    books.addMember(new BookMember(book.id(), "member", MemberRole.COLLABORATOR, NOW));

    assertError(() -> service.create(book.id(), "member"), ErrorCode.FORBIDDEN);
    assertError(() -> service.create(book.id(), "stranger"), ErrorCode.NOT_FOUND);
    assertError(() -> service.create("missing", "owner"), ErrorCode.NOT_FOUND);
    assertThat(invites.invites).isEmpty();
  }

  @Test
  void invalidTamperedAndExpiredTokensShareOneUnavailableResult() {
    String token = service.create(book.id(), "owner").token();
    GuestCaptureService expiredAtBoundary =
        new GuestCaptureService(books, invites, stories, clockAt(NOW.plus(Duration.ofDays(30))));

    assertError(() -> service.resolve(token + "x"), ErrorCode.NOT_FOUND);
    assertError(() -> expiredAtBoundary.resolve(token), ErrorCode.NOT_FOUND);
    assertThatThrownBy(() -> expiredAtBoundary.resolve(token))
        .hasMessage("讲述邀请不存在或已失效");
    assertError(() -> service.resolve(" "), ErrorCode.NOT_FOUND);
    assertError(() -> expiredAtBoundary.submit(token, "一".repeat(20)), ErrorCode.NOT_FOUND);
    assertThat(stories.findByBookId(book.id())).isEmpty();
  }

  @Test
  void submitValidatesContentAndRecordsInviteAsSource() {
    String token = service.create(book.id(), "owner").token();

    Story story = service.submit(token, "  " + "一".repeat(20) + "  ");
    assertThat(story.bookId()).isEqualTo(book.id());
    assertThat(story.authorId()).isEqualTo(invites.invites.values().iterator().next().id());
    assertThat(story.content()).hasSize(20);
    assertThat(story.status()).isEqualTo(StoryStatus.DRAFT);
    assertThat(story.wordCount()).isEqualTo(20);
    assertThat(stories.findByBookId(book.id())).containsExactly(story);

    assertError(() -> service.submit(token, "短"), ErrorCode.STORY_TOO_SHORT);
    assertError(() -> service.submit(token, null), ErrorCode.STORY_TOO_SHORT);
    assertError(() -> service.submit(token, "字".repeat(5001)), ErrorCode.VALIDATION_FAILED);
    assertThat(service.submit(token, "字".repeat(5000)).wordCount()).isEqualTo(5000);
    assertThat(stories.findByBookId(book.id())).hasSize(2);
  }

  @Test
  void ownerListsOnlyActiveInvitesOfThisBookWithoutSecrets() {
    String first = service.create(book.id(), "owner").token();
    String second = service.create(book.id(), "owner").token();
    Book otherBook = books.seed("另一本书", "other-owner");
    service.create(otherBook.id(), "other-owner");
    String firstId = invites.findByTokenHash(GuestCaptureService.hash(first)).orElseThrow().id();
    String secondId = invites.findByTokenHash(GuestCaptureService.hash(second)).orElseThrow().id();

    assertThat(service.list(book.id(), "owner"))
        .extracting(GuestCaptureInviteSummary::id)
        .containsExactlyInAnyOrder(firstId, secondId);
    assertThat(service.list(book.id(), "owner"))
        .allSatisfy(view -> {
          assertThat(view.createdAt()).isEqualTo(NOW);
          assertThat(view.expiresAt()).isEqualTo(NOW.plus(Duration.ofDays(30)));
        });
    assertThat(new GuestCaptureService(
        books, invites, stories, clockAt(NOW.plus(Duration.ofDays(30)))).list(book.id(), "owner"))
        .isEmpty();
  }

  @Test
  void onlyOwnerCanListOrRevokeInvitesOfThisBook() {
    String token = service.create(book.id(), "owner").token();
    String inviteId = invites.findByTokenHash(GuestCaptureService.hash(token)).orElseThrow().id();
    books.addMember(new BookMember(book.id(), "member", MemberRole.COLLABORATOR, NOW));
    Book otherBook = books.seed("另一本书", "other-owner");

    assertError(() -> service.list(book.id(), "member"), ErrorCode.FORBIDDEN);
    assertError(() -> service.list(book.id(), "stranger"), ErrorCode.NOT_FOUND);
    assertError(() -> service.list("missing", "owner"), ErrorCode.NOT_FOUND);
    assertError(() -> service.revoke(book.id(), inviteId, "member"), ErrorCode.FORBIDDEN);
    assertError(() -> service.revoke(book.id(), inviteId, "stranger"), ErrorCode.NOT_FOUND);
    assertError(() -> service.revoke(otherBook.id(), inviteId, "other-owner"), ErrorCode.NOT_FOUND);
    assertThat(service.list(book.id(), "owner")).extracting(GuestCaptureInviteSummary::id)
        .containsExactly(inviteId);
  }

  @Test
  void revokedInviteCannotBeResolvedSubmittedOrRevokedAgainButStoriesRemain() {
    String token = service.create(book.id(), "owner").token();
    String inviteId = invites.findByTokenHash(GuestCaptureService.hash(token)).orElseThrow().id();
    Story received = service.submit(token, "这是一段已经收到的家人的讲述，不能被撤销操作删除。");

    service.revoke(book.id(), inviteId, "owner");

    assertError(() -> service.resolve(token), ErrorCode.NOT_FOUND);
    assertError(() -> service.submit(token, "撤销之后不应该再收到这一段讲述内容。"), ErrorCode.NOT_FOUND);
    assertError(() -> service.revoke(book.id(), inviteId, "owner"), ErrorCode.NOT_FOUND);
    assertThat(stories.findByBookId(book.id())).containsExactly(received);
    assertThat(service.list(book.id(), "owner")).isEmpty();
  }

  private static Clock clockAt(Instant instant) {
    return Clock.fixed(instant, ZoneOffset.UTC);
  }

  private static void assertError(Runnable action, ErrorCode expected) {
    assertThatThrownBy(action::run)
        .isInstanceOf(BusinessException.class)
        .extracting(e -> ((BusinessException) e).errorCode())
        .isEqualTo(expected);
  }

  private static final class MemoryInvites implements GuestCaptureInviteRepository {
    private final Map<String, GuestCaptureInvite> invites = new LinkedHashMap<>();
    private final Set<String> revoked = new HashSet<>();

    @Override
    public void save(GuestCaptureInvite invite) {
      invites.put(invite.tokenHash(), invite);
    }

    @Override
    public Optional<GuestCaptureInvite> findByTokenHash(String tokenHash) {
      return Optional.ofNullable(invites.get(tokenHash))
          .filter(invite -> !revoked.contains(invite.id()));
    }

    @Override
    public List<GuestCaptureInviteSummary> findActiveByBookId(String bookId, Instant now) {
      return invites.values().stream()
          .filter(invite -> invite.bookId().equals(bookId))
          .filter(invite -> invite.activeAt(now) && !revoked.contains(invite.id()))
          .sorted(Comparator.comparing(GuestCaptureInvite::createdAt).reversed())
          .map(invite -> new GuestCaptureInviteSummary(
              invite.id(), invite.createdAt(), invite.expiresAt()))
          .toList();
    }

    @Override
    public boolean revoke(String id, String bookId, Instant now) {
      return invites.values().stream()
          .filter(invite -> invite.id().equals(id) && invite.bookId().equals(bookId))
          .filter(invite -> invite.activeAt(now) && !revoked.contains(id))
          .findFirst()
          .map(invite -> revoked.add(id))
          .orElse(false);
    }
  }
}
