package io.r0ad.echobook.presentation.api;

import io.r0ad.echobook.application.book.BookService;
import io.r0ad.echobook.application.book.BookArchiveService;
import io.r0ad.echobook.common.ApiResponse;
import io.r0ad.echobook.domain.book.Book;
import io.r0ad.echobook.domain.book.MemberRole;
import io.r0ad.echobook.domain.user.User;
import io.r0ad.echobook.domain.user.UserRepository;
import io.r0ad.echobook.presentation.web.CurrentUserResolver;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.validation.Valid;
import java.io.IOException;
import java.util.List;
import tools.jackson.databind.ObjectMapper;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import java.nio.charset.StandardCharsets;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/books")
public class BookController {

  private final BookService books;
  private final UserRepository users;
  private final io.r0ad.echobook.application.book.BookDeletionService deletion;
  private final io.r0ad.echobook.application.book.BookLifecycleService lifecycle;
  private final io.r0ad.echobook.application.book.BookExportService exportService;
  private final BookArchiveService archiveService;
  private final ObjectMapper objectMapper;
  private final CurrentUserResolver currentUser;

  public BookController(
      BookService books,
      UserRepository users,
      io.r0ad.echobook.application.book.BookDeletionService deletion,
      io.r0ad.echobook.application.book.BookLifecycleService lifecycle,
      io.r0ad.echobook.application.book.BookExportService exportService,
      BookArchiveService archiveService,
      ObjectMapper objectMapper,
      CurrentUserResolver currentUser) {
    this.books = books;
    this.users = users;
    this.deletion = deletion;
    this.lifecycle = lifecycle;
    this.exportService = exportService;
    this.archiveService = archiveService;
    this.objectMapper = objectMapper;
    this.currentUser = currentUser;
  }

  @GetMapping
  public ApiResponse<List<Views.BookView>> list(HttpServletRequest request) {
    User user = currentUser.resolve(request);
    return ApiResponse.ok(
        books.listForUser(user.id()).stream()
            .map(book -> Views.BookView.of(book, books.roleFor(book.id(), user.id())))
            .toList());
  }

  @PostMapping
  public ResponseEntity<ApiResponse<Views.BookView>> create(
      @Valid @RequestBody CreateBookRequest body, HttpServletRequest request) {
    User user = currentUser.resolve(request);
    Book book = books.create(user.id(), body.title(), body.subtitle(), body.dedication());
    return ResponseEntity.status(HttpStatus.CREATED)
        .body(ApiResponse.ok(Views.BookView.of(book, MemberRole.OWNER)));
  }

  @GetMapping("/{bookId}")
  public ApiResponse<Views.BookView> get(
      @PathVariable String bookId, HttpServletRequest request) {
    User user = currentUser.resolve(request);
    return ApiResponse.ok(
        Views.BookView.of(books.getForMember(bookId, user.id()), books.roleFor(bookId, user.id())));
  }

  @DeleteMapping("/{bookId}")
  public ApiResponse<Void> purge(@PathVariable String bookId, HttpServletRequest request) {
    User user = currentUser.resolve(request);
    deletion.purge(bookId, user.id());
    return ApiResponse.ok(null);
  }

  @GetMapping("/trash")
  public ApiResponse<List<Views.TrashedBookView>> listTrash(HttpServletRequest request) {
    User user = currentUser.resolve(request);
    return ApiResponse.ok(lifecycle.listTrash(user.id()).stream()
        .map(Views.TrashedBookView::of)
        .toList());
  }

  @PostMapping("/{bookId}:trash")
  public ApiResponse<Views.TrashedBookView> trash(
      @PathVariable String bookId, HttpServletRequest request) {
    User user = currentUser.resolve(request);
    return ApiResponse.ok(Views.TrashedBookView.of(lifecycle.trash(bookId, user.id())));
  }

  @PostMapping("/{bookId}:restore")
  public ApiResponse<Void> restore(@PathVariable String bookId, HttpServletRequest request) {
    User user = currentUser.resolve(request);
    lifecycle.restore(bookId, user.id());
    return ApiResponse.ok(null);
  }

  @GetMapping("/{bookId}/export")
  public ResponseEntity<io.r0ad.echobook.application.book.BookExport> exportArchive(
      @PathVariable String bookId, HttpServletRequest request) {
    User user = currentUser.resolve(request);
    var archive = exportService.export(bookId, user.id());
    return ResponseEntity.ok()
        .contentType(MediaType.APPLICATION_JSON)
        .header(
            HttpHeaders.CONTENT_DISPOSITION,
            ContentDisposition.attachment()
                .filename("echobook-" + bookId + ".json", StandardCharsets.UTF_8)
                .build()
                .toString())
        .body(archive);
  }

  @GetMapping("/{bookId}/archive")
  public void exportPortableBundle(
      @PathVariable String bookId, HttpServletRequest request, HttpServletResponse response)
      throws IOException {
    User user = currentUser.resolve(request);
    var archive = archiveService.prepare(bookId, user.id());
    byte[] manifest = objectMapper.writeValueAsBytes(archive.manifest());

    response.setStatus(HttpStatus.OK.value());
    response.setContentType("application/zip");
    response.setHeader(
        HttpHeaders.CONTENT_DISPOSITION,
        ContentDisposition.attachment()
            .filename("echobook-" + bookId + ".echobook", StandardCharsets.UTF_8)
            .build()
            .toString());
    archiveService.write(archive, manifest, response.getOutputStream());
  }

  @GetMapping("/{bookId}/members")
  public ApiResponse<List<MemberResponse>> members(
      @PathVariable String bookId, HttpServletRequest request) {
    User user = currentUser.resolve(request);
    return ApiResponse.ok(books.listMembers(bookId, user.id()).stream()
        .map(m -> MemberResponse.of(m, users.findById(m.userId()).orElse(null))).toList());
  }

  @PostMapping("/{bookId}/members")
  public ResponseEntity<ApiResponse<MemberResponse>> addMember(
      @PathVariable String bookId,
      @Valid @RequestBody AddMemberRequest body,
      HttpServletRequest request) {
    User user = currentUser.resolve(request);
    var member = books.addMember(bookId, user.id(), body.email(), body.role());
    return ResponseEntity.status(HttpStatus.CREATED)
        .body(ApiResponse.ok(MemberResponse.of(member, users.findById(member.userId()).orElse(null))));
  }

  @PutMapping("/{bookId}/members/{userId}")
  public ApiResponse<MemberResponse> changeRole(
      @PathVariable String bookId,
      @PathVariable String userId,
      @Valid @RequestBody ChangeRoleRequest body,
      HttpServletRequest request) {
    User actor = currentUser.resolve(request);
    books.changeMemberRole(bookId, actor.id(), userId, body.role());
    var member = books.listMembers(bookId, actor.id()).stream()
        .filter(m -> m.userId().equals(userId)).findFirst().orElseThrow();
    return ApiResponse.ok(MemberResponse.of(member, users.findById(member.userId()).orElse(null)));
  }

  @DeleteMapping("/{bookId}/members/{userId}")
  public ApiResponse<Void> removeMember(
      @PathVariable String bookId,
      @PathVariable String userId,
      HttpServletRequest request) {
    User actor = currentUser.resolve(request);
    books.removeMember(bookId, actor.id(), userId);
    return ApiResponse.ok(null);
  }

  public record AddMemberRequest(@jakarta.validation.constraints.NotBlank String email,
                                 @jakarta.validation.constraints.NotNull io.r0ad.echobook.domain.book.MemberRole role) {}

  public record ChangeRoleRequest(
      @jakarta.validation.constraints.NotNull io.r0ad.echobook.domain.book.MemberRole role) {}

  public record MemberResponse(String bookId, String userId, String email, String displayName,
      io.r0ad.echobook.domain.book.MemberRole role, java.time.Instant createdAt) {
    static MemberResponse of(io.r0ad.echobook.domain.book.BookMember m, User user) {
      return new MemberResponse(m.bookId(), m.userId(),
          user == null ? null : user.email(), user == null ? null : user.displayName(),
          m.role(), m.createdAt());
    }
  }
}
