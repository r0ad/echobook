package io.r0ad.echobook.presentation.api;

import io.r0ad.echobook.application.guest.GuestCaptureService;
import io.r0ad.echobook.common.ApiResponse;
import io.r0ad.echobook.domain.story.Story;
import io.r0ad.echobook.domain.user.User;
import io.r0ad.echobook.presentation.web.CurrentUserResolver;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1")
public class GuestCaptureController {

  private final GuestCaptureService service;
  private final CurrentUserResolver currentUser;

  public GuestCaptureController(GuestCaptureService service, CurrentUserResolver currentUser) {
    this.service = service;
    this.currentUser = currentUser;
  }

  @PostMapping("/books/{bookId}/capture-invites")
  public ResponseEntity<ApiResponse<CreatedInviteView>> create(
      @PathVariable String bookId, HttpServletRequest request) {
    User user = currentUser.resolve(request);
    GuestCaptureService.CreatedInvite created = service.create(bookId, user.id());
    return ResponseEntity.status(HttpStatus.CREATED)
        .body(ApiResponse.ok(new CreatedInviteView(
            created.token(), created.bookId(), created.expiresAt().toString())));
  }

  @GetMapping("/public/capture-invites/{token}")
  public ApiResponse<PublicInviteView> get(@PathVariable String token) {
    GuestCaptureService.PublicInvite invite = service.resolve(token);
    return ApiResponse.ok(new PublicInviteView(invite.bookTitle(), invite.expiresAt().toString()));
  }

  @PostMapping("/public/capture-invites/{token}/stories")
  public ResponseEntity<ApiResponse<SubmittedStoryView>> submit(
      @PathVariable String token, @RequestBody GuestStoryRequest body) {
    Story story = service.submit(token, body.content());
    return ResponseEntity.status(HttpStatus.CREATED)
        .body(ApiResponse.ok(new SubmittedStoryView(
            story.id(), story.wordCount(), story.createdAt().toString())));
  }

  public record GuestStoryRequest(String content) {
  }

  public record CreatedInviteView(String token, String bookId, String expiresAt) {
  }

  public record PublicInviteView(String bookTitle, String expiresAt) {
  }

  public record SubmittedStoryView(String id, int wordCount, String createdAt) {
  }
}
