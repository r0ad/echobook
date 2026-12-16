package io.r0ad.echobook.presentation.api;

import io.r0ad.echobook.application.memory.MemoryService;
import io.r0ad.echobook.common.ApiResponse;
import io.r0ad.echobook.common.BusinessException;
import io.r0ad.echobook.common.ErrorCode;
import io.r0ad.echobook.domain.memory.MemoryStatus;
import io.r0ad.echobook.domain.user.User;
import io.r0ad.echobook.presentation.web.CurrentUserResolver;
import jakarta.servlet.http.HttpServletRequest;
import java.util.ArrayList;
import java.util.List;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1")
public class MemoryController {

  private final MemoryService memories;
  private final CurrentUserResolver currentUser;

  public MemoryController(MemoryService memories, CurrentUserResolver currentUser) {
    this.memories = memories;
    this.currentUser = currentUser;
  }

  @PostMapping("/stories/{storyId}:extract-memories")
  public ApiResponse<List<Views.MemoryView>> extract(
      @PathVariable String storyId, HttpServletRequest request) {
    String userId = currentUser.resolve(request).id();
    return ApiResponse.ok(memories.extract(userId, storyId).stream()
        .map(Views.MemoryView::of)
        .toList());
  }

  @GetMapping("/books/{bookId}/memories")
  public ApiResponse<List<Views.MemoryView>> list(
      @PathVariable String bookId,
      @RequestParam(required = false) String status,
      HttpServletRequest request) {
    String userId = currentUser.resolve(request).id();
    return ApiResponse.ok(memories.list(userId, bookId, parseStatuses(status)).stream()
        .map(Views.MemoryView::of)
        .toList());
  }

  @PostMapping("/memories/{memoryId}:confirm")
  public ApiResponse<Views.MemoryView> confirm(
      @PathVariable String memoryId, HttpServletRequest request) {
    String userId = currentUser.resolve(request).id();
    return ApiResponse.ok(Views.MemoryView.of(memories.confirm(userId, memoryId)));
  }

  @PostMapping("/memories/{memoryId}:dismiss")
  public ApiResponse<Views.MemoryView> dismiss(
      @PathVariable String memoryId, HttpServletRequest request) {
    String userId = currentUser.resolve(request).id();
    return ApiResponse.ok(Views.MemoryView.of(memories.dismiss(userId, memoryId)));
  }

  @GetMapping("/books/{bookId}/memory-conflicts")
  public ApiResponse<List<MemoryService.ConflictGroup>> conflicts(
      @PathVariable String bookId, HttpServletRequest request) {
    String userId = currentUser.resolve(request).id();
    return ApiResponse.ok(memories.conflicts(userId, bookId));
  }

  @PostMapping("/memories/{memoryId}:resolve-conflict")
  public ApiResponse<Views.MemoryView> resolveConflict(
      @PathVariable String memoryId, HttpServletRequest request) {
    String userId = currentUser.resolve(request).id();
    return ApiResponse.ok(Views.MemoryView.of(memories.resolveConflict(userId, memoryId)));
  }

  private static List<MemoryStatus> parseStatuses(String status) {
    if (status == null || status.isBlank()) {
      return List.of();
    }
    List<MemoryStatus> result = new ArrayList<>();
    for (String part : status.split(",")) {
      try {
        result.add(MemoryStatus.valueOf(part.strip().toUpperCase(java.util.Locale.ROOT)));
      } catch (IllegalArgumentException e) {
        throw new BusinessException(ErrorCode.VALIDATION_FAILED, "status 只能是 pending/confirmed/dismissed");
      }
    }
    return result;
  }
}
