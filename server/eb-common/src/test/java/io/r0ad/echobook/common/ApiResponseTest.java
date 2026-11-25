package io.r0ad.echobook.common;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

class ApiResponseTest {

  @AfterEach
  void clear() {
    RequestContext.clear();
  }

  @Test
  void okCarriesSuccessCodeAndRequestId() {
    RequestContext.setRequestId("req-1");

    ApiResponse<String> response = ApiResponse.ok("hello");

    assertThat(response.code()).isEqualTo("0");
    assertThat(response.message()).isEqualTo("ok");
    assertThat(response.data()).isEqualTo("hello");
    assertThat(response.requestId()).isEqualTo("req-1");
    assertThat(response.success()).isTrue();
  }

  @Test
  void errorUsesCodeAndDefaultMessage() {
    RequestContext.setRequestId("req-2");

    ApiResponse<Void> response = ApiResponse.error(ErrorCode.NOT_FOUND, null);

    assertThat(response.code()).isEqualTo("EB-40401");
    assertThat(response.message()).isEqualTo("资源不存在");
    assertThat(response.data()).isNull();
    assertThat(response.requestId()).isEqualTo("req-2");
    assertThat(response.success()).isFalse();
  }

  @Test
  void errorKeepsCustomMessage() {
    ApiResponse<Void> response = ApiResponse.error(ErrorCode.VALIDATION_FAILED, "标题不能为空");

    assertThat(response.message()).isEqualTo("标题不能为空");
  }
}
