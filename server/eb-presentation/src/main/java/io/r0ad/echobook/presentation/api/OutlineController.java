package io.r0ad.echobook.presentation.api;

import io.r0ad.echobook.application.outline.OutlineService;
import io.r0ad.echobook.common.ApiResponse;
import io.r0ad.echobook.common.BusinessException;
import io.r0ad.echobook.common.ErrorCode;
import io.r0ad.echobook.domain.outline.OutlineTheme;
import io.r0ad.echobook.presentation.web.CurrentUserResolver;
import jakarta.servlet.http.HttpServletRequest;
import java.util.List;
import java.util.Locale;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1")
public class OutlineController {

  private final OutlineService outlines;
  private final CurrentUserResolver currentUser;

  public OutlineController(OutlineService outlines, CurrentUserResolver currentUser) {
    this.outlines = outlines;
    this.currentUser = currentUser;
  }

  @PostMapping("/books/{bookId}/outline:generate")
  public ApiResponse<Views.OutlineView> generate(
      @PathVariable String bookId, HttpServletRequest request) {
    String userId = currentUser.resolve(request).id();
    return ApiResponse.ok(Views.OutlineView.of(outlines.generate(userId, bookId)));
  }

  @GetMapping("/books/{bookId}/outline")
  public ApiResponse<Views.OutlineView> get(
      @PathVariable String bookId,
      @RequestParam(name = "version", required = false) Integer version,
      HttpServletRequest request) {
    String userId = currentUser.resolve(request).id();
    return ApiResponse.ok(Views.OutlineView.of(outlines.get(userId, bookId, version)));
  }

  @PutMapping("/books/{bookId}/outline")
  public ApiResponse<Views.OutlineView> revise(
      @PathVariable String bookId,
      @RequestBody ReviseRequest body,
      HttpServletRequest request) {
    String userId = currentUser.resolve(request).id();
    var edits = body == null || body.chapters() == null ? List.<OutlineService.ChapterEdit>of()
        : body.chapters().stream()
            .map(c -> c == null ? null
                : new OutlineService.ChapterEdit(theme(c.theme()), c.title(), c.storyIds()))
            .toList();
    return ApiResponse.ok(Views.OutlineView.of(outlines.revise(userId, bookId, body == null ? null : body.baseVersion(), edits)));
  }

  private static OutlineTheme theme(String raw) {
    if (raw == null || raw.isBlank()) {
      return null;
    }
    try {
      return OutlineTheme.valueOf(raw.trim().toUpperCase(Locale.ROOT));
    } catch (IllegalArgumentException e) {
      throw new BusinessException(ErrorCode.VALIDATION_FAILED, "未知的章节主题");
    }
  }

  public record ReviseRequest(Integer baseVersion, List<ChapterRequest> chapters) {}

  public record ChapterRequest(
      String theme, String title, List<String> storyIds) {}
}
