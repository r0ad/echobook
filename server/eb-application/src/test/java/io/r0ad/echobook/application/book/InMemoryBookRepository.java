package io.r0ad.echobook.application.book;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import io.r0ad.echobook.domain.book.Book;
import io.r0ad.echobook.domain.book.BookMember;
import io.r0ad.echobook.domain.book.BookRepository;
import io.r0ad.echobook.domain.book.BookStatus;
import io.r0ad.echobook.domain.book.MemberRole;
import io.r0ad.echobook.domain.book.TrashedBook;

public class InMemoryBookRepository implements BookRepository {

  private final Map<String, Book> books = new LinkedHashMap<>();
  private final List<BookMember> members = new ArrayList<>();
  private final Map<String, Instant> trashed = new LinkedHashMap<>();

  @Override
  public void save(Book book) {
    books.put(book.id(), book);
  }

  @Override
  public Optional<Book> findById(String bookId) {
    return Optional.ofNullable(books.get(bookId));
  }

  @Override
  public List<Book> findByMember(String userId) {
    return books.values().stream()
        .filter(book -> isMember(book.id(), userId))
        .sorted((a, b) -> b.updatedAt().compareTo(a.updatedAt()))
        .toList();
  }

  @Override
  public void addMember(BookMember member) {
    members.add(member);
  }

  @Override
  public boolean isMember(String bookId, String userId) {
    return !trashed.containsKey(bookId) && members.stream()
        .anyMatch(m -> m.bookId().equals(bookId) && m.userId().equals(userId));
  }

  @Override
  public Optional<MemberRole> roleOf(String bookId, String userId) {
    if (trashed.containsKey(bookId)) {
      return Optional.empty();
    }
    return members.stream()
        .filter(m -> m.bookId().equals(bookId) && m.userId().equals(userId))
        .map(BookMember::role)
        .findFirst();
  }

  @Override
  public List<BookMember> listMembers(String bookId) {
    return members.stream().filter(m -> m.bookId().equals(bookId)).toList();
  }

  @Override
  public void updateMemberRole(String bookId, String userId, MemberRole role) {
    for (int i = 0; i < members.size(); i++) {
      BookMember m = members.get(i);
      if (m.bookId().equals(bookId) && m.userId().equals(userId) && m.role() != MemberRole.OWNER) {
        members.set(i, new BookMember(bookId, userId, role, m.createdAt()));
      }
    }
  }

  @Override
  public void removeMember(String bookId, String userId) {
    members.removeIf(m -> m.bookId().equals(bookId) && m.userId().equals(userId)
        && m.role() != MemberRole.OWNER);
  }

  @Override
  public void deleteCascade(String bookId) {
    books.remove(bookId);
    trashed.remove(bookId);
    members.removeIf(m -> m.bookId().equals(bookId));
  }

  @Override
  public boolean markTrashed(String bookId, String trashedBy, Instant trashedAt) {
    if (!books.containsKey(bookId) || trashed.containsKey(bookId)) {
      return false;
    }
    trashed.put(bookId, trashedAt);
    return true;
  }

  @Override
  public boolean restore(String bookId, Instant restoredAt) {
    return books.containsKey(bookId) && trashed.remove(bookId) != null;
  }

  @Override
  public List<TrashedBook> findTrashedByOwner(String ownerId) {
    return trashed.entrySet().stream()
        .filter(e -> books.get(e.getKey()).ownerId().equals(ownerId))
        .sorted((a, b) -> b.getValue().compareTo(a.getValue()))
        .map(e -> new TrashedBook(books.get(e.getKey()), e.getValue()))
        .toList();
  }

  @Override
  public Optional<TrashedBook> findTrashedById(String bookId) {
    Instant at = trashed.get(bookId);
    return at == null ? Optional.empty() : Optional.of(new TrashedBook(books.get(bookId), at));
  }

  @Override
  public List<TrashedBook> findTrashedBefore(Instant cutoff) {
    return trashed.entrySet().stream()
        .filter(e -> !e.getValue().isAfter(cutoff))
        .map(e -> new TrashedBook(books.get(e.getKey()), e.getValue()))
        .toList();
  }

  public Book seed(String title, String ownerId) {
    Instant now = Instant.parse("2026-11-25T02:00:00Z");
    String id = UUID.randomUUID().toString();
    Book book = new Book(id, title, null, null, ownerId, BookStatus.DRAFTING, now, now);
    save(book);
    addMember(new BookMember(id, ownerId, MemberRole.OWNER, now));
    return book;
  }

  public static Clock fixedClock() {
    return Clock.fixed(Instant.parse("2026-11-25T03:00:00Z"), ZoneOffset.UTC);
  }
}
