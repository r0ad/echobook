package io.r0ad.echobook.presentation.api;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record CreateBookRequest(
    @NotBlank(message = "不能为空") @Size(max = 80, message = "最多 80 个字符") String title,
    @Size(max = 120, message = "最多 120 个字符") String subtitle,
    @Size(max = 300, message = "最多 300 个字符") String dedication) {
}
