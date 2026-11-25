package io.r0ad.echobook.presentation.api;

import jakarta.validation.constraints.Size;

public record CreateConversationRequest(
    @Size(max = 36, message = "讲述者标识最多 36 个字符") String storytellerId) {}
