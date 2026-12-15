package io.r0ad.echobook.presentation.api;

import io.r0ad.echobook.application.draft.DraftService;
import io.r0ad.echobook.application.draft.ParagraphRevision;
import io.r0ad.echobook.common.ApiResponse;
import io.r0ad.echobook.common.BusinessException;
import io.r0ad.echobook.common.ErrorCode;
import io.r0ad.echobook.domain.draft.DraftWithParagraphs;
import io.r0ad.echobook.presentation.web.CurrentUserResolver;
import jakarta.servlet.http.HttpServletRequest;
import java.util.List;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1")
public class DraftController {

  private final DraftService drafts;
  private final CurrentUserResolver currentUser;

  public DraftController(DraftService drafts, CurrentUserResolver currentUser) {
    this.drafts = drafts;
    this.currentUser = currentUser;
  }

  @PostMapping("/stories/{storyId}:generate-draft")
  public ApiResponse<Views.DraftView> generate(
      @PathVariable String storyId, HttpServletRequest request) {
    String userId = currentUser.resolve(request).id();
    return ApiResponse.ok(Views.DraftView.of(drafts.generate(userId, storyId)));
  }

  @GetMapping("/drafts/{draftId}")
  public ApiResponse<Views.DraftView> get(
      @PathVariable String draftId, HttpServletRequest request) {
    String userId = currentUser.resolve(request).id();
    return ApiResponse.ok(Views.DraftView.of(drafts.get(userId, draftId)));
  }

  @GetMapping("/stories/{storyId}/drafts")
  public ApiResponse<List<Views.DraftVersionView>> versions(
      @PathVariable String storyId, HttpServletRequest request) {
    String userId = currentUser.resolve(request).id();
    return ApiResponse.ok(
        drafts.listVersions(userId, storyId).stream().map(Views.DraftVersionView::of).toList());
  }

  @PostMapping("/books/{bookId}/drafts/{draftId}:revise")
  public ApiResponse<Views.DraftView> revise(
      @PathVariable String bookId,
      @PathVariable String draftId,
      @RequestBody ReviseDraftRequest body,
      HttpServletRequest request) {
    String userId = currentUser.resolve(request).id();
    if (body == null || body.baseVersion() == null) {
      throw new BusinessException(ErrorCode.VALIDATION_FAILED, "基准版本不能为空");
    }
    List<ParagraphRevision> paragraphs =
        body.paragraphs() == null
            ? null
            : body.paragraphs().stream()
                .map(
                    paragraph ->
                        paragraph == null
                            ? null
                            : new ParagraphRevision(paragraph.text(), paragraph.sourceQuote()))
                .toList();
    DraftWithParagraphs revised =
        drafts.revise(
            userId, bookId, draftId, body.baseVersion(), body.title(), paragraphs);
    return ApiResponse.ok(Views.DraftView.of(revised));
  }

  public record ReviseDraftRequest(
      Integer baseVersion, String title, List<ParagraphRequest> paragraphs) {}

  public record ParagraphRequest(String text, String sourceQuote) {}
}
