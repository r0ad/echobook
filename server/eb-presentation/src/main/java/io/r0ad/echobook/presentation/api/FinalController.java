package io.r0ad.echobook.presentation.api;

import io.r0ad.echobook.application.draft.FinalSelectionService;
import io.r0ad.echobook.common.ApiResponse;
import io.r0ad.echobook.domain.draft.FinalStatus;
import io.r0ad.echobook.presentation.web.CurrentUserResolver;
import jakarta.servlet.http.HttpServletRequest;
import java.util.List;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1")
public class FinalController {

  private final FinalSelectionService finals;
  private final CurrentUserResolver currentUser;

  public FinalController(FinalSelectionService finals, CurrentUserResolver currentUser) {
    this.finals = finals;
    this.currentUser = currentUser;
  }

  @PutMapping("/books/{bookId}/stories/{storyId}/final")
  public ApiResponse<Views.FinalStatusView> confirm(
      @PathVariable String bookId,
      @PathVariable String storyId,
      @RequestBody(required = false) ConfirmFinalRequest body,
      HttpServletRequest request) {
    String userId = currentUser.resolve(request).id();
    // 不在控制器提前校验 source / draftId：先交给服务做成员与归属鉴权，
    // 保证非成员得到 404 而不是能区分请求内容的 400。
    FinalStatus status =
        finals.confirm(
            userId,
            bookId,
            storyId,
            body == null ? null : body.source(),
            body == null ? null : body.draftId());
    return ApiResponse.ok(Views.FinalStatusView.of(status));
  }

  @GetMapping("/books/{bookId}/finals")
  public ApiResponse<List<Views.FinalStatusView>> list(
      @PathVariable String bookId, HttpServletRequest request) {
    String userId = currentUser.resolve(request).id();
    return ApiResponse.ok(
        finals.list(userId, bookId).stream().map(Views.FinalStatusView::of).toList());
  }

  public record ConfirmFinalRequest(String source, String draftId) {}
}
