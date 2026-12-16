package io.r0ad.echobook.application.share;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import io.r0ad.echobook.application.book.BookService;
import io.r0ad.echobook.common.BusinessException;
import io.r0ad.echobook.domain.share.ShareLink;
import io.r0ad.echobook.domain.share.ShareLinkRepository;
import io.r0ad.echobook.domain.share.ShareLinkSummary;
import io.r0ad.echobook.domain.share.SharedDraft;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.junit.jupiter.api.Test;

class ShareLinkServiceTest {
  private static final Instant NOW = Instant.parse("2026-12-16T00:00:00Z");

  private final MemoryLinks links = new MemoryLinks();
  private final BookService books = new BookService(null, null, Clock.fixed(NOW, ZoneOffset.UTC)) {
    @Override
    public void requireWriter(String bookId, String userId) {
      if (!"writer".equals(userId) || !"book-1".equals(bookId)) {
        throw new BusinessException(io.r0ad.echobook.common.ErrorCode.FORBIDDEN, "无权限");
      }
    }
  };
  private final ShareLinkService service =
      new ShareLinkService(books, links, Clock.fixed(NOW, ZoneOffset.UTC));

  ShareLinkServiceTest() {
    links.drafts.put("draft-1", new SharedDraft("我的<书>", "第一稿", List.of("第一段 & 第二段")));
  }

  @Test
  void writerCreatesSevenDayLinkStoredOnlyAsHash() {
    ShareLinkService.Created created = service.create("writer", "book-1", "draft-1");

    assertThat(created.url()).startsWith("/s/").doesNotContain(" ");
    assertThat(created.expiresAt()).isEqualTo(NOW.plus(ShareLinkService.TTL));
    assertThat(links.items()).singleElement().satisfies(link -> {
      assertThat(link.bookId()).isEqualTo("book-1");
      assertThat(link.draftId()).isEqualTo("draft-1");
      assertThat(link.tokenHash()).isEqualTo(ShareLinkService.hash(created.url().substring(3)));
      assertThat(link.tokenHash()).doesNotContain(created.url().substring(3));
      assertThat(link.tokenHash()).hasSize(64);
    });
    assertThat(service.read(created.url().substring(3)).paragraphs()).containsExactly("第一段 & 第二段");
  }

  @Test
  void readerRejectsUnknownAndExpiredTokens() {
    ShareLinkService.Created created = service.create("writer", "book-1", "draft-1");
    String token = created.url().substring(3);
    ShareLinkService expired = new ShareLinkService(
        books, links, Clock.fixed(created.expiresAt(), ZoneOffset.UTC));

    assertThatThrownBy(() -> service.read("not-a-token")).isInstanceOf(BusinessException.class);
    assertThatThrownBy(() -> expired.read(token)).isInstanceOf(BusinessException.class);
  }

  @Test
  void nonWriterAndMissingDraftCannotCreateLink() {
    assertThatThrownBy(() -> service.create("reader", "book-1", "draft-1"))
        .isInstanceOf(BusinessException.class);
    assertThatThrownBy(() -> service.create("writer", "book-1", "missing"))
        .isInstanceOf(BusinessException.class);
    assertThat(links.items()).isEmpty();
  }

  @Test
  void writerRevokesLinkAndTokenStopsWorkingWhileOtherLinksStayValid() {
    ShareLinkService.Created first = service.create("writer", "book-1", "draft-1");
    ShareLinkService.Created second = service.create("writer", "book-1", "draft-1");

    assertThatThrownBy(() -> service.revoke("reader", "book-1", first.id()))
        .isInstanceOf(BusinessException.class);
    service.revoke("writer", "book-1", first.id());

    assertThatThrownBy(() -> service.read(first.url().substring(3)))
        .isInstanceOf(BusinessException.class);
    assertThat(service.read(second.url().substring(3)).draftTitle()).isEqualTo("第一稿");
    assertThatThrownBy(() -> service.revoke("writer", "book-1", first.id()))
        .isInstanceOf(BusinessException.class);
  }

  @Test
  void writerListsLinksWithoutExposingTokenHash() {
    ShareLinkService.Created created = service.create("writer", "book-1", "draft-1");

    assertThat(service.list("writer", "book-1")).singleElement().satisfies(item -> {
      assertThat(item.id()).isEqualTo(created.id());
      assertThat(item.draftTitle()).isEqualTo("第一稿");
      assertThat(item.revokedAt()).isNull();
      assertThat(item.toString()).doesNotContain(links.items().get(0).tokenHash());
    });
    assertThatThrownBy(() -> service.list("reader", "book-1"))
        .isInstanceOf(BusinessException.class);
  }

  private static final class MemoryLinks implements ShareLinkRepository {
    private final List<ShareLink> saved = new ArrayList<>();
    private final java.util.Set<String> revoked = new java.util.HashSet<>();
    private final Map<String, SharedDraft> drafts = new HashMap<>();

    List<ShareLink> items() {
      return saved;
    }

    @Override
    public void save(ShareLink link) {
      saved.add(link);
    }

    @Override
    public Optional<ShareLink> findByTokenHash(String tokenHash) {
      return saved.stream().filter(link -> !revoked.contains(link.id()))
          .filter(link -> link.tokenHash().equals(tokenHash)).findFirst();
    }

    @Override
    public boolean revoke(String bookId, String id, Instant revokedAt) {
      boolean matched = saved.stream().anyMatch(link -> link.id().equals(id) && link.bookId().equals(bookId));
      return matched && revoked.add(id);
    }

    @Override
    public List<ShareLinkSummary> listByBook(String bookId) {
      return saved.stream().filter(link -> link.bookId().equals(bookId)).map(link -> new ShareLinkSummary(
          link.id(), link.draftId(), "第一稿", link.createdAt(), link.expiresAt(),
          revoked.contains(link.id()) ? link.expiresAt() : null)).toList();
    }

    @Override
    public Optional<SharedDraft> readDraft(String bookId, String draftId) {
      return "book-1".equals(bookId) ? Optional.ofNullable(drafts.get(draftId)) : Optional.empty();
    }
  }
}
