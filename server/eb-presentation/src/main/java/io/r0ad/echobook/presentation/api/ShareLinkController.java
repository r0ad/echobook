package io.r0ad.echobook.presentation.api;

import io.r0ad.echobook.application.share.ShareLinkService;
import io.r0ad.echobook.common.ApiResponse;
import io.r0ad.echobook.common.BusinessException;
import io.r0ad.echobook.domain.share.SharedDraft;
import io.r0ad.echobook.presentation.web.CurrentUserResolver;
import jakarta.servlet.http.HttpServletRequest;
import java.time.Instant;
import java.util.List;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RestController;

/** 限时只读分享：生成链接需要书内写权限；阅读页不要求登录且不暴露任何成员信息。 */
@RestController
public class ShareLinkController {
  private final ShareLinkService shares;
  private final CurrentUserResolver currentUser;

  public ShareLinkController(ShareLinkService shares, CurrentUserResolver currentUser) {
    this.shares = shares;
    this.currentUser = currentUser;
  }

  @PostMapping("/api/v1/books/{bookId}/drafts/{draftId}/share-links")
  public ApiResponse<ShareCreatedView> create(
      @PathVariable String bookId, @PathVariable String draftId, HttpServletRequest request) {
    String userId = currentUser.resolve(request).id();
    ShareLinkService.Created created = shares.create(userId, bookId, draftId);
    return ApiResponse.ok(new ShareCreatedView(created.id(), created.url(), created.expiresAt()));
  }

  @DeleteMapping("/api/v1/books/{bookId}/share-links/{id}")
  public ApiResponse<Void> revoke(
      @PathVariable String bookId, @PathVariable String id, HttpServletRequest request) {
    shares.revoke(currentUser.resolve(request).id(), bookId, id);
    return ApiResponse.ok(null);
  }

  @GetMapping("/api/v1/books/{bookId}/share-links")
  public ApiResponse<List<ShareLinkSummaryView>> list(
      @PathVariable String bookId, HttpServletRequest request) {
    String userId = currentUser.resolve(request).id();
    return ApiResponse.ok(shares.list(userId, bookId).stream().map(ShareLinkSummaryView::from).toList());
  }

  @GetMapping(value = "/s/{token}", produces = MediaType.TEXT_HTML_VALUE)
  public ResponseEntity<String> read(@PathVariable String token) {
    try {
      return ResponseEntity.ok()
          .contentType(new MediaType(MediaType.TEXT_HTML, java.nio.charset.StandardCharsets.UTF_8))
          .body(render(shares.read(token)));
    } catch (BusinessException exception) {
      return ResponseEntity.status(404)
          .contentType(new MediaType(MediaType.TEXT_HTML, java.nio.charset.StandardCharsets.UTF_8))
          .body("<!doctype html><html lang=\"zh-CN\"><meta charset=\"utf-8\"><title>链接已失效</title>"
              + "<body><main><h1>这份分享已失效</h1><p>链接不存在或已超过有效期。</p></main></body></html>");
    }
  }

  private static String render(SharedDraft draft) {
    StringBuilder html = new StringBuilder(512);
    html.append("<!doctype html><html lang=\"zh-CN\"><head><meta charset=\"utf-8\">")
        .append("<meta name=\"viewport\" content=\"width=device-width,initial-scale=1\">")
        .append("<title>").append(escape(draft.bookTitle())).append(" · 只读分享</title>")
        .append("<style>")
        .append("body{margin:0;background:#f7f3ea;color:#2b241d;font-family:Georgia,'Noto Serif SC',serif;line-height:1.9}")
        .append("main{max-width:720px;margin:0 auto;padding:48px 24px}h1{font-size:2rem;line-height:1.3}")
        .append("h2{font-size:1.35rem;color:#6b5038;font-weight:500}article p{white-space:pre-wrap;margin:1.1em 0}")
        .append("footer{margin-top:48px;color:#7a6a58;font-size:.85rem;border-top:1px solid #ddd2be;padding-top:16px}")
        .append("</style></head><body><main><header><h1>").append(escape(draft.bookTitle()))
        .append("</h1><h2>").append(escape(draft.draftTitle())).append("</h2></header><article>");
    for (String paragraph : draft.paragraphs()) {
      html.append("<p>").append(escape(paragraph)).append("</p>");
    }
    html.append("</article><footer>回声册 · 只读分享</footer></main></body></html>");
    return html.toString();
  }

  private static String escape(String text) {
    if (text == null) {
      return "";
    }
    return text.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;")
        .replace("\"", "&quot;").replace("'", "&#39;");
  }

  public record ShareCreatedView(String id, String url, Instant expiresAt) {}
  public record ShareLinkSummaryView(
      String id, String draftId, String draftTitle, Instant createdAt, Instant expiresAt, Instant revokedAt) {
    static ShareLinkSummaryView from(io.r0ad.echobook.domain.share.ShareLinkSummary item) {
      return new ShareLinkSummaryView(item.id(), item.draftId(), item.draftTitle(),
          item.createdAt(), item.expiresAt(), item.revokedAt());
    }
  }
}
