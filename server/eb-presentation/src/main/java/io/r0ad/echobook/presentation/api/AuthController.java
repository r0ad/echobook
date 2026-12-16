package io.r0ad.echobook.presentation.api;

import io.r0ad.echobook.application.auth.AuthService;
import io.r0ad.echobook.common.ApiResponse;
import io.r0ad.echobook.domain.user.User;
import io.r0ad.echobook.presentation.web.CurrentUserResolver;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/auth")
public class AuthController {

  private final AuthService auth;
  private final CurrentUserResolver currentUser;

  public AuthController(AuthService auth, CurrentUserResolver currentUser) {
    this.auth = auth;
    this.currentUser = currentUser;
  }

  @PostMapping("/register")
  public ResponseEntity<ApiResponse<AuthView>> register(@Valid @RequestBody RegisterRequest request) {
    AuthView view = AuthView.of(auth.register(request.email(), request.password(), request.displayName()));
    return ResponseEntity.status(HttpStatus.CREATED).body(ApiResponse.ok(view));
  }

  @PostMapping("/login")
  public ApiResponse<AuthView> login(
      @Valid @RequestBody LoginRequest request, HttpServletRequest http) {
    return ApiResponse.ok(AuthView.of(auth.login(
        request.email(),
        request.password(),
        http.getRemoteAddr(),
        http.getHeader("User-Agent"))));
  }

  @PostMapping("/logout")
  public ResponseEntity<Void> logout() {
    return ResponseEntity.noContent().build();
  }

  @DeleteMapping("/account")
  public ApiResponse<AccountDeletionView> deleteAccount(
      @Valid @RequestBody DeleteAccountRequest request, HttpServletRequest httpRequest) {
    User current = currentUser.resolve(httpRequest);
    return ApiResponse.ok(
        AccountDeletionView.of(auth.requestDeletion(current.id(), request.password())));
  }

  @PostMapping("/account/restore")
  public ApiResponse<AuthView> restoreAccount(@Valid @RequestBody RestoreAccountRequest request) {
    return ApiResponse.ok(AuthView.of(auth.restoreAccount(request.email(), request.password())));
  }

  @GetMapping("/me")
  public ApiResponse<AuthView.UserView> me(HttpServletRequest request) {
    return ApiResponse.ok(AuthView.UserView.of(currentUser.resolve(request)));
  }

  public record DeleteAccountRequest(@NotBlank(message = "请输入当前密码") String password) {}

  public record RestoreAccountRequest(
      @NotBlank(message = "请输入邮箱") String email,
      @NotBlank(message = "请输入密码") String password) {}
}
