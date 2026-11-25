package io.r0ad.echobook.presentation.api;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import io.r0ad.echobook.application.memory.MemoryService;
import io.r0ad.echobook.common.BusinessException;
import io.r0ad.echobook.common.ErrorCode;
import io.r0ad.echobook.domain.memory.Memory;
import io.r0ad.echobook.domain.memory.MemoryStatus;
import io.r0ad.echobook.domain.memory.MemoryType;
import io.r0ad.echobook.domain.user.User;
import io.r0ad.echobook.presentation.web.CurrentUserResolver;
import io.r0ad.echobook.presentation.web.GlobalExceptionHandler;
import java.time.Instant;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.validation.beanvalidation.LocalValidatorFactoryBean;

class MemoryControllerTest {

  private static final Instant NOW = Instant.parse("2026-11-25T03:00:00Z");

  private MemoryService service;
  private CurrentUserResolver currentUser;
  private MockMvc mockMvc;

  @BeforeEach
  void setUp() {
    service = mock(MemoryService.class);
    currentUser = mock(CurrentUserResolver.class);
    when(currentUser.resolve(any())).thenReturn(
        new User("u1", "u1", "演示用户", NOW));
    LocalValidatorFactoryBean validator = new LocalValidatorFactoryBean();
    validator.afterPropertiesSet();
    mockMvc = MockMvcBuilders
        .standaloneSetup(new MemoryController(service, currentUser))
        .setControllerAdvice(new GlobalExceptionHandler())
        .setValidator(validator)
        .build();
  }

  @Test
  void extractReturnsMemories() throws Exception {
    when(service.extract("u1", "s1")).thenReturn(List.of(memory("m1")));

    mockMvc.perform(post("/api/v1/stories/s1:extract-memories"))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.code").value("0"))
        .andExpect(jsonPath("$.data[0].id").value("m1"))
        .andExpect(jsonPath("$.data[0].type").value("place"))
        .andExpect(jsonPath("$.data[0].status").value("pending"))
        .andExpect(jsonPath("$.data[0].quote").value("小时候父亲带我去城南电影院看电影"));
  }

  @Test
  void listPassesStatusFilter() throws Exception {
    when(service.list(eq("u1"), eq("b1"), any()))
        .thenReturn(List.of(memory("m1")));

    mockMvc.perform(get("/api/v1/books/b1/memories").param("status", "confirmed"))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.data").isArray());
  }

  @Test
  void invalidStatusIsBadRequest() throws Exception {
    mockMvc.perform(get("/api/v1/books/b1/memories").param("status", "bogus"))
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.code").value("EB-40001"));
  }

  @Test
  void confirmReturnsUpdatedMemory() throws Exception {
    Memory confirmed = memory("m1").withStatus(MemoryStatus.CONFIRMED, NOW.plusSeconds(5));
    when(service.confirm("u1", "m1")).thenReturn(confirmed);

    mockMvc.perform(post("/api/v1/memories/m1:confirm"))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.data.status").value("confirmed"));
  }

  @Test
  void nonMemberGetsNotFound() throws Exception {
    when(service.confirm("u1", "missing"))
        .thenThrow(new BusinessException(ErrorCode.NOT_FOUND, "记忆不存在"));

    mockMvc.perform(post("/api/v1/memories/missing:confirm"))
        .andExpect(status().isNotFound())
        .andExpect(jsonPath("$.code").value("EB-40401"));
  }

  private static Memory memory(String id) {
    return Memory.candidate(
        id, "b1", "s1", MemoryType.PLACE, "城南电影院",
        "小时候父亲带我去城南电影院看电影", NOW);
  }
}
