package io.r0ad.echobook.application.book;

import io.r0ad.echobook.common.BusinessException;
import io.r0ad.echobook.common.ErrorCode;
import io.r0ad.echobook.domain.book.BookInvite;
import io.r0ad.echobook.domain.book.BookInviteRepository;
import io.r0ad.echobook.domain.book.BookMember;
import io.r0ad.echobook.domain.book.BookRepository;
import io.r0ad.echobook.domain.book.MemberRole;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Base64;
import java.util.HexFormat;
import java.util.UUID;

/** 所有者生成限时、一次性的邀请令牌；受邀账号凭令牌加入并取得约定角色。 */
public class InviteService {
  private final BookRepository books;
  private final BookInviteRepository invites;
  private final Clock clock;
  private final SecureRandom random = new SecureRandom();

  public InviteService(BookRepository books, BookInviteRepository invites, Clock clock) {
    this.books = books;
    this.invites = invites;
    this.clock = clock;
  }

  public record CreatedInvite(String token, String bookId, MemberRole role, Instant expiresAt) {}

  public CreatedInvite create(String bookId, String actorId, MemberRole role, long expiresInHours) {
    MemberRole actorRole = books.roleOf(bookId, actorId)
        .orElseThrow(() -> new BusinessException(ErrorCode.NOT_FOUND, "书不存在"));
    if (actorRole != MemberRole.OWNER) {
      throw new BusinessException(ErrorCode.FORBIDDEN, "只有所有者可以邀请成员");
    }
    if (role == null || role == MemberRole.OWNER) {
      throw new BusinessException(ErrorCode.VALIDATION_FAILED, "邀请角色不能是所有者");
    }
    if (expiresInHours < 1 || expiresInHours > 168) {
      throw new BusinessException(ErrorCode.VALIDATION_FAILED, "有效期需在 1 至 168 小时之间");
    }
    byte[] bytes = new byte[24];
    random.nextBytes(bytes);
    String token = Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
    Instant now = clock.instant();
    Instant expiresAt = now.plus(Duration.ofHours(expiresInHours));
    invites.save(new BookInvite(UUID.randomUUID().toString(), bookId, hash(token), role, actorId,
        now, expiresAt, null, null));
    return new CreatedInvite(token, bookId, role, expiresAt);
  }

  public String accept(String token, String userId) {
    String tokenHash = hash(token == null ? "" : token);
    Instant now = clock.instant();
    BookInvite invite = invites.findByTokenHash(tokenHash)
        .filter(i -> i.acceptedAt() == null && now.isBefore(i.expiresAt()))
        .orElseThrow(() -> new BusinessException(ErrorCode.NOT_FOUND, "邀请不存在或已失效"));
    if (!invites.markAccepted(invite.id(), userId, now)) {
      throw new BusinessException(ErrorCode.NOT_FOUND, "邀请不存在或已失效");
    }
    if (!books.isMember(invite.bookId(), userId)) {
      books.addMember(new BookMember(invite.bookId(), userId, invite.role(), now));
    }
    return invite.bookId();
  }

  private static String hash(String token) {
    try {
      MessageDigest digest = MessageDigest.getInstance("SHA-256");
      return HexFormat.of().formatHex(digest.digest(token.getBytes(StandardCharsets.UTF_8)));
    } catch (NoSuchAlgorithmException e) {
      throw new IllegalStateException(e);
    }
  }
}
