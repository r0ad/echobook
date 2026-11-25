package io.r0ad.echobook.presentation.api;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record PostMessageRequest(
    @NotBlank(message = "不能为空") @Size(max = 2000, message = "最多 2000 个字符") String content) {}
