package io.r0ad.echobook.presentation.api;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record CreateStoryRequest(
    @NotBlank(message = "不能为空") @Size(max = 5000, message = "最多 5000 个字") String content,
    String status) {
}
