package io.r0ad.echobook.presentation.api;

import io.r0ad.echobook.application.book.InviteService;
import io.r0ad.echobook.common.ApiResponse;
import io.r0ad.echobook.domain.book.MemberRole;
import io.r0ad.echobook.presentation.web.CurrentUserResolver;
import jakarta.servlet.http.HttpServletRequest;
import java.time.Instant;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1")
public class InviteController {
  private final InviteService invites;
  private final CurrentUserResolver currentUser;

  public InviteController(InviteService invites, CurrentUserResolver currentUser) {
    this.invites = invites;
    this.currentUser = currentUser;
  }

  public record CreateInviteRequest(MemberRole role, Long expiresInHours) {}

  public record InviteResponse(String token, String bookId, MemberRole role, Instant expiresAt) {}

  public record AcceptResponse(String bookId) {}

  @PostMapping("/books/{bookId}/invites")
  public ResponseEntity<ApiResponse<InviteResponse>> create(
      @PathVariable String bookId, @RequestBody CreateInviteRequest body, HttpServletRequest request) {
    String actorId = currentUser.resolve(request).id();
    long hours = body.expiresInHours() == null ? 72 : body.expiresInHours();
    var created = invites.create(bookId, actorId, body.role(), hours);
    return ResponseEntity.status(HttpStatus.CREATED).body(ApiResponse.ok(
        new InviteResponse(created.token(), created.bookId(), created.role(), created.expiresAt())));
  }

  @PostMapping("/invites/{token}/accept")
  public ApiResponse<AcceptResponse> accept(@PathVariable String token, HttpServletRequest request) {
    String userId = currentUser.resolve(request).id();
    return ApiResponse.ok(new AcceptResponse(invites.accept(token, userId)));
  }
}
