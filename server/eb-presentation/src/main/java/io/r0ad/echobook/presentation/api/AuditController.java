package io.r0ad.echobook.presentation.api;

import io.r0ad.echobook.application.audit.AuditService;
import io.r0ad.echobook.common.ApiResponse;
import io.r0ad.echobook.domain.user.User;
import io.r0ad.echobook.presentation.web.CurrentUserResolver;
import jakarta.servlet.http.HttpServletRequest;
import java.util.List;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/audit-logs")
public class AuditController {

  private final AuditService audits;
  private final CurrentUserResolver currentUser;

  public AuditController(AuditService audits, CurrentUserResolver currentUser) {
    this.audits = audits;
    this.currentUser = currentUser;
  }

  @GetMapping
  public ApiResponse<List<AuditLogView>> mine(
      @RequestParam(defaultValue = "50") int limit, HttpServletRequest request) {
    User user = currentUser.resolve(request);
    return ApiResponse.ok(
        audits.listVisibleTo(user.id(), limit).stream().map(AuditLogView::of).toList());
  }
}
