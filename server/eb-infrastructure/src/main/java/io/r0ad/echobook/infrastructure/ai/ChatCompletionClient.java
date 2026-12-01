package io.r0ad.echobook.infrastructure.ai;

/** 一次非流式 chat completion；实现负责超时与把供应商错误转成 AiUnavailableException。 */
@FunctionalInterface
public interface ChatCompletionClient {

  /**
   * @return 模型文本，非空（实现保证 strip 后非空，否则抛 AiUnavailableException）
   */
  String complete(String systemPrompt, String userPrompt, int maxTokens);
}
