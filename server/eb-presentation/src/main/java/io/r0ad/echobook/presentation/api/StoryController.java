package io.r0ad.echobook.presentation.api;

import io.r0ad.echobook.application.story.StoryService;
import io.r0ad.echobook.common.ApiResponse;
import io.r0ad.echobook.common.BusinessException;
import io.r0ad.echobook.common.ErrorCode;
import io.r0ad.echobook.domain.story.Story;
import io.r0ad.echobook.domain.story.StoryStatus;
import io.r0ad.echobook.domain.user.User;
import io.r0ad.echobook.presentation.web.CurrentUserResolver;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import java.util.List;
import java.util.Locale;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/books/{bookId}/stories")
public class StoryController {

  private final StoryService stories;
  private final CurrentUserResolver currentUser;

  public StoryController(StoryService stories, CurrentUserResolver currentUser) {
    this.stories = stories;
    this.currentUser = currentUser;
  }

  @GetMapping
  public ApiResponse<List<Views.StoryView>> list(
      @PathVariable String bookId, HttpServletRequest request) {
    User user = currentUser.resolve(request);
    return ApiResponse.ok(
        stories.list(bookId, user.id()).stream().map(Views.StoryView::of).toList());
  }

  @PostMapping
  public ResponseEntity<ApiResponse<Views.StoryView>> create(
      @PathVariable String bookId,
      @Valid @RequestBody CreateStoryRequest body,
      @RequestHeader(value = "Idempotency-Key", required = false) String idempotencyKey,
      HttpServletRequest request) {
    User user = currentUser.resolve(request);
    Story story = stories.add(
        bookId, user.id(), body.content(), parseStatus(body.status()), idempotencyKey);
    return ResponseEntity.status(HttpStatus.CREATED)
        .body(ApiResponse.ok(Views.StoryView.of(story)));
  }

  private static StoryStatus parseStatus(String raw) {
    if (raw == null || raw.isBlank()) {
      return StoryStatus.DRAFT;
    }
    try {
      return StoryStatus.valueOf(raw.strip().toUpperCase(Locale.ROOT));
    } catch (IllegalArgumentException e) {
      throw new BusinessException(ErrorCode.VALIDATION_FAILED, "status 只能是 draft 或 done");
    }
  }
}
