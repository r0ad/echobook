package io.r0ad.echobook.application.guest;

import io.r0ad.echobook.common.BusinessException;
import io.r0ad.echobook.common.ErrorCode;
import io.r0ad.echobook.domain.book.Book;
import io.r0ad.echobook.domain.book.BookRepository;
import io.r0ad.echobook.domain.book.MemberRole;
import io.r0ad.echobook.domain.guest.GuestCaptureInvite;
import io.r0ad.echobook.domain.guest.GuestCaptureInviteRepository;
import io.r0ad.echobook.domain.guest.GuestCaptureInviteSummary;
import io.r0ad.echobook.domain.story.Story;
import io.r0ad.echobook.domain.story.StoryRepository;
import io.r0ad.echobook.domain.story.StoryStatus;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Base64;
import java.util.HexFormat;
import java.util.List;
import java.util.UUID;

public class GuestCaptureService {

  public static final Duration INVITE_TTL = Duration.ofDays(30);
  private static final String UNAVAILABLE = "讲述邀请不存在或已失效";

  private final BookRepository books;
  private final GuestCaptureInviteRepository invites;
  private final StoryRepository stories;
  private final Clock clock;
  private final SecureRandom random = new SecureRandom();

  public GuestCaptureService(
      BookRepository books,
      GuestCaptureInviteRepository invites,
      StoryRepository stories,
      Clock clock) {
    this.books = books;
    this.invites = invites;
    this.stories = stories;
    this.clock = clock;
  }

  public CreatedInvite create(String bookId, String actorId) {
    MemberRole role = books.roleOf(bookId, actorId)
        .orElseThrow(() -> new BusinessException(ErrorCode.NOT_FOUND, "书不存在"));
    if (role != MemberRole.OWNER) {
      throw new BusinessException(ErrorCode.FORBIDDEN, "只有书的所有者可以生成讲述邀请");
    }
    byte[] bytes = new byte[32];
    random.nextBytes(bytes);
    String token = Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
    Instant now = clock.instant();
    Instant expiresAt = now.plus(INVITE_TTL);
    GuestCaptureInvite invite = new GuestCaptureInvite(
        UUID.randomUUID().toString(), bookId, hash(token), actorId, now, expiresAt);
    invites.save(invite);
    return new CreatedInvite(invite.id(), token, bookId, expiresAt);
  }

  public PublicInvite resolve(String token) {
    GuestCaptureInvite invite = requireActive(token);
    Book book = books.findById(invite.bookId())
        .orElseThrow(() -> unavailable());
    return new PublicInvite(book.title(), invite.expiresAt());
  }

  public Story submit(String token, String content) {
    GuestCaptureInvite invite = requireActive(token);
    String stripped = content == null ? "" : content.strip();
    int length = stripped.length();
    if (length < Story.MIN_CHARS) {
      throw new BusinessException(ErrorCode.STORY_TOO_SHORT);
    }
    if (length > Story.MAX_CHARS) {
      throw new BusinessException(ErrorCode.VALIDATION_FAILED, "讲述最多 5000 个字");
    }
    Instant now = clock.instant();
    // The invitation id is an opaque provenance marker, never a logged-in user id.
    Story story = new Story(
        UUID.randomUUID().toString(), invite.bookId(), invite.id(), stripped,
        StoryStatus.DRAFT, length, now, now);
    stories.save(story);
    return story;
  }

  public List<GuestCaptureInviteSummary> list(String bookId, String actorId) {
    requireOwner(bookId, actorId);
    return invites.findActiveByBookId(bookId, clock.instant());
  }

  public void revoke(String bookId, String inviteId, String actorId) {
    requireOwner(bookId, actorId);
    if (!invites.revoke(inviteId, bookId, clock.instant())) {
      throw unavailable();
    }
  }

  private void requireOwner(String bookId, String actorId) {
    MemberRole role = books.roleOf(bookId, actorId)
        .orElseThrow(() -> new BusinessException(ErrorCode.NOT_FOUND, "书不存在"));
    if (role != MemberRole.OWNER) {
      throw new BusinessException(ErrorCode.FORBIDDEN, "只有书的所有者可以管理讲述邀请");
    }
  }

  private GuestCaptureInvite requireActive(String token) {
    if (token == null || token.isBlank()) {
      throw unavailable();
    }
    Instant now = clock.instant();
    return invites.findByTokenHash(hash(token))
        .filter(invite -> invite.activeAt(now))
        .orElseThrow(() -> unavailable());
  }

  private static BusinessException unavailable() {
    return new BusinessException(ErrorCode.NOT_FOUND, UNAVAILABLE);
  }

  static String hash(String token) {
    try {
      MessageDigest digest = MessageDigest.getInstance("SHA-256");
      return HexFormat.of().formatHex(digest.digest(token.getBytes(StandardCharsets.UTF_8)));
    } catch (NoSuchAlgorithmException e) {
      throw new IllegalStateException("SHA-256 unavailable", e);
    }
  }

  public record CreatedInvite(String id, String token, String bookId, Instant expiresAt) {
  }

  public record PublicInvite(String bookTitle, Instant expiresAt) {
  }
}
