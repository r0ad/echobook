package io.r0ad.echobook.presentation.api;

import io.r0ad.echobook.application.draft.FinalSelectionService;
import io.r0ad.echobook.common.ApiResponse;
import io.r0ad.echobook.common.BusinessException;
import io.r0ad.echobook.common.ErrorCode;
import io.r0ad.echobook.domain.draft.FinalSource;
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
      @RequestBody ConfirmFinalRequest body,
      HttpServletRequest request) {
    String userId = currentUser.resolve(request).id();
    if (body == null || body.source() == null || body.source().isBlank()) {
      throw new BusinessException(ErrorCode.VALIDATION_FAILED, "确认方式不能为空");
    }
    FinalSource source;
    try {
      source = FinalSource.valueOf(body.source());
    } catch (IllegalArgumentException error) {
      throw new BusinessException(ErrorCode.VALIDATION_FAILED, "确认方式不合法");
    }
    String draftId = body.draftId() == null ? null : body.draftId().strip();
    if (source == FinalSource.ORIGINAL) {
      if (draftId != null && !draftId.isEmpty()) {
        throw new BusinessException(ErrorCode.VALIDATION_FAILED, "使用讲述原话时不能指定成稿");
      }
      draftId = null;
    } else if (draftId == null || draftId.isEmpty()) {
      throw new BusinessException(ErrorCode.VALIDATION_FAILED, "请选择要确认的成稿");
    }
    FinalStatus status = finals.confirm(userId, bookId, storyId, source, draftId);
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
