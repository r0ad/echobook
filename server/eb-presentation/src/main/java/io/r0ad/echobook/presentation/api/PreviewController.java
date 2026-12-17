package io.r0ad.echobook.presentation.api;

import io.r0ad.echobook.application.render.PreviewResult;
import io.r0ad.echobook.application.render.PreviewService;
import io.r0ad.echobook.presentation.web.CurrentUserResolver;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** 预览 PDF：只读，返回字节流与页数。 */
@RestController
@RequestMapping("/api/v1")
public class PreviewController {

  private final PreviewService previews;
  private final CurrentUserResolver currentUser;

  public PreviewController(PreviewService previews, CurrentUserResolver currentUser) {
    this.previews = previews;
    this.currentUser = currentUser;
  }

  @PostMapping("/books/{bookId}:render-preview")
  public ResponseEntity<byte[]> render(
      @PathVariable String bookId, HttpServletRequest request) {
    PreviewResult result = previews.render(currentUser.resolve(request).id(), bookId);
    return ResponseEntity.ok()
        .contentType(MediaType.APPLICATION_PDF)
        .header(HttpHeaders.CONTENT_DISPOSITION,
            "attachment; filename=\"preview-" + bookId + ".pdf\"")
        .header("X-Preview-Pages", String.valueOf(result.pages()))
        .header("X-Preview-Unoutlined-Stories", String.valueOf(result.unoutlinedStories()))
        .body(result.pdf());
  }
}
