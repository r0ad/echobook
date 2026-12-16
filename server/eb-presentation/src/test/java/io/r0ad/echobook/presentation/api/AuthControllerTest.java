package io.r0ad.echobook.presentation.api;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.nullable;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.mock;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import io.r0ad.echobook.application.auth.AuthService;
import io.r0ad.echobook.application.auth.AuthenticatedUser;
import io.r0ad.echobook.common.BusinessException;
import io.r0ad.echobook.common.ErrorCode;
import io.r0ad.echobook.domain.auth.IssuedToken;
import io.r0ad.echobook.domain.user.AccountStatus;
import io.r0ad.echobook.domain.user.User;
import io.r0ad.echobook.presentation.web.CurrentUserResolver;
import io.r0ad.echobook.presentation.web.GlobalExceptionHandler;
import java.time.Instant;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.validation.beanvalidation.LocalValidatorFactoryBean;

class AuthControllerTest {

  private static final Instant NOW = Instant.parse("2026-12-01T00:00:00Z");
  private static final User USER = new User("u1", "demo@echobook.local", "演示用户", NOW, "h");

  private AuthService auth;
  private CurrentUserResolver currentUser;
  private MockMvc mockMvc;

  @BeforeEach
  void setUp() {
    auth = mock(AuthService.class);
    currentUser = mock(CurrentUserResolver.class);
    LocalValidatorFactoryBean validator = new LocalValidatorFactoryBean();
    validator.afterPropertiesSet();
    mockMvc = MockMvcBuilders.standaloneSetup(new AuthController(auth, currentUser))
        .setControllerAdvice(new GlobalExceptionHandler())
        .setValidator(validator)
        .build();
  }

  @Test
  void registerReturns201WithToken() throws Exception {
    given(auth.register(any(), any(), any()))
        .willReturn(new AuthenticatedUser(USER, new IssuedToken("jwt-1", NOW.plusSeconds(60))));

    mockMvc.perform(post("/api/v1/auth/register")
            .contentType(MediaType.APPLICATION_JSON)
            .content("{\"email\":\"demo@echobook.local\",\"password\":\"password123\",\"displayName\":\"演示\"}"))
        .andExpect(status().isCreated())
        .andExpect(jsonPath("$.data.token").value("jwt-1"))
        .andExpect(jsonPath("$.data.user.email").value("demo@echobook.local"));
  }

  @Test
  void duplicateEmailReturns409() throws Exception {
    given(auth.register(any(), any(), any()))
        .willThrow(new BusinessException(ErrorCode.EMAIL_ALREADY_EXISTS));

    mockMvc.perform(post("/api/v1/auth/register")
            .contentType(MediaType.APPLICATION_JSON)
            .content("{\"email\":\"demo@echobook.local\",\"password\":\"password123\",\"displayName\":\"演示\"}"))
        .andExpect(status().isConflict())
        .andExpect(jsonPath("$.code").value("EB-40901"));
  }

  @Test
  void shortPasswordReturns400() throws Exception {
    mockMvc.perform(post("/api/v1/auth/register")
            .contentType(MediaType.APPLICATION_JSON)
            .content("{\"email\":\"a@b.com\",\"password\":\"short\",\"displayName\":\"演示\"}"))
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.code").value("EB-40001"));
  }

  @Test
  void loginReturnsTokenAndWrongPasswordIs401() throws Exception {
    given(auth.login(eq("demo@echobook.local"), eq("password123"), anyString(), nullable(String.class)))
        .willReturn(new AuthenticatedUser(USER, new IssuedToken("jwt-2", NOW.plusSeconds(60))));
    given(auth.login(eq("demo@echobook.local"), eq("wrong"), anyString(), nullable(String.class)))
        .willThrow(new BusinessException(ErrorCode.UNAUTHENTICATED));

    mockMvc.perform(post("/api/v1/auth/login")
            .contentType(MediaType.APPLICATION_JSON)
            .content("{\"email\":\"demo@echobook.local\",\"password\":\"password123\"}"))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.data.token").value("jwt-2"));

    mockMvc.perform(post("/api/v1/auth/login")
            .contentType(MediaType.APPLICATION_JSON)
            .content("{\"email\":\"demo@echobook.local\",\"password\":\"wrong\"}"))
        .andExpect(status().isUnauthorized())
        .andExpect(jsonPath("$.code").value("EB-40101"));
  }

  @Test
  void logoutReturns204AndMeReturnsUser() throws Exception {
    given(currentUser.resolve(any())).willReturn(USER);

    mockMvc.perform(post("/api/v1/auth/logout")).andExpect(status().isNoContent());
    mockMvc.perform(get("/api/v1/auth/me"))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.data.id").value("u1"));
  }

  @Test
  void deleteAccountRequiresPasswordAndReturnsCoolingOffSchedule() throws Exception {
    User pending = USER.requestDeletion(NOW);
    given(currentUser.resolve(any())).willReturn(USER);
    given(auth.requestDeletion("u1", "password123")).willReturn(pending);
    given(auth.requestDeletion("u1", "wrong")).willThrow(
        new BusinessException(ErrorCode.UNAUTHENTICATED));

    mockMvc.perform(delete("/api/v1/auth/account")
            .contentType(MediaType.APPLICATION_JSON)
            .content("{\"password\":\"password123\"}"))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.data.status").value("PENDING_DELETION"))
        .andExpect(jsonPath("$.data.deletionDueAt").value("2026-12-31T00:00:00Z"));

    mockMvc.perform(delete("/api/v1/auth/account")
            .contentType(MediaType.APPLICATION_JSON)
            .content("{\"password\":\"wrong\"}"))
        .andExpect(status().isUnauthorized())
        .andExpect(jsonPath("$.code").value("EB-40101"));
  }

  @Test
  void pendingLoginReturns403AndRestoreReturnsNewSession() throws Exception {
    given(auth.login(eq("demo@echobook.local"), eq("password123"), any(), any()))
        .willThrow(new BusinessException(ErrorCode.ACCOUNT_PENDING_DELETION));
    given(auth.restoreAccount("demo@echobook.local", "password123"))
        .willReturn(new AuthenticatedUser(USER, new IssuedToken("jwt-restored", NOW.plusSeconds(60))));

    mockMvc.perform(post("/api/v1/auth/login")
            .contentType(MediaType.APPLICATION_JSON)
            .content("{\"email\":\"demo@echobook.local\",\"password\":\"password123\"}"))
        .andExpect(status().isForbidden())
        .andExpect(jsonPath("$.code").value("EB-40302"));
    mockMvc.perform(post("/api/v1/auth/account/restore")
            .contentType(MediaType.APPLICATION_JSON)
            .content("{\"email\":\"demo@echobook.local\",\"password\":\"password123\"}"))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.data.token").value("jwt-restored"))
        .andExpect(jsonPath("$.data.user.id").value("u1"));
    assertThat(AccountStatus.ACTIVE.code()).isEqualTo(1);
  }
}
