package io.r0ad.echobook.application.share;

import io.r0ad.echobook.application.book.BookService;
import io.r0ad.echobook.common.BusinessException;
import io.r0ad.echobook.common.ErrorCode;
import io.r0ad.echobook.domain.share.ShareLink;
import io.r0ad.echobook.domain.share.ShareLinkRepository;
import io.r0ad.echobook.domain.share.ShareLinkSummary;
import io.r0ad.echobook.domain.share.SharedDraft;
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
import java.util.List;

/** 成稿只读分享：可写成员生成限时链接，持链接者无需登录即可阅读该成稿。 */
public class ShareLinkService {

  public static final Duration TTL = Duration.ofDays(7);
  private final BookService books;
  private final ShareLinkRepository links;
  private final Clock clock;
  private final SecureRandom random = new SecureRandom();

  public ShareLinkService(BookService books, ShareLinkRepository links, Clock clock) {
    this.books = books;
    this.links = links;
    this.clock = clock;
  }

  public Created create(String userId, String bookId, String draftId) {
    books.requireWriter(bookId, userId);
    links.readDraft(bookId, draftId)
        .orElseThrow(() -> new BusinessException(ErrorCode.NOT_FOUND, "成稿不存在"));
    byte[] bytes = new byte[32];
    random.nextBytes(bytes);
    String token = Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
    Instant now = clock.instant();
    Instant expiresAt = now.plus(TTL);
    String id = UUID.randomUUID().toString();
    links.save(new ShareLink(id, bookId, draftId, hash(token), now, expiresAt));
    return new Created(id, "/s/" + token, expiresAt);
  }

  public void revoke(String userId, String bookId, String id) {
    books.requireWriter(bookId, userId);
    if (!links.revoke(bookId, id, clock.instant())) {
      throw new BusinessException(ErrorCode.NOT_FOUND, "分享链接不存在或已撤销");
    }
  }

  public List<ShareLinkSummary> list(String userId, String bookId) {
    books.requireWriter(bookId, userId);
    return links.listByBook(bookId);
  }

  public SharedDraft read(String token) {
    if (token == null || token.isBlank()) {
      throw new BusinessException(ErrorCode.NOT_FOUND, "分享链接不存在或已过期");
    }
    Instant now = clock.instant();
    ShareLink link = links.findByTokenHash(hash(token))
        .filter(found -> found.expiresAt().isAfter(now))
        .orElseThrow(() -> new BusinessException(ErrorCode.NOT_FOUND, "分享链接不存在或已过期"));
    return links.readDraft(link.bookId(), link.draftId())
        .orElseThrow(() -> new BusinessException(ErrorCode.NOT_FOUND, "分享链接不存在或已过期"));
  }

  static String hash(String token) {
    try {
      byte[] digest = MessageDigest.getInstance("SHA-256")
          .digest(token.getBytes(StandardCharsets.UTF_8));
      return HexFormat.of().formatHex(digest);
    } catch (NoSuchAlgorithmException exception) {
      throw new IllegalStateException("SHA-256 不可用", exception);
    }
  }

  public record Created(String id, String url, Instant expiresAt) {}
}
