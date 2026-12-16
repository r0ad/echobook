package io.r0ad.echobook.domain.conversation;

import java.util.List;

/**
 * 追问生成端口。实现必须自行吞掉网络/解析异常，返回降级回复，不得抛给调用方。
 */
public interface ReplyGenerator {

  Reply generate(Prompt prompt);

  record Prompt(
      String bookTitle,
      List<String> recentStories,
      String userMessage,
      int replyIndex,
      List<String> memoryContext,
      String priorSummary) {

    public Prompt(
        String bookTitle, List<String> recentStories, String userMessage, int replyIndex) {
      this(bookTitle, recentStories, userMessage, replyIndex, List.of(), "");
    }

    public Prompt(
        String bookTitle,
        List<String> recentStories,
        String userMessage,
        int replyIndex,
        List<String> memoryContext) {
      this(bookTitle, recentStories, userMessage, replyIndex, memoryContext, "");
    }

    public Prompt(
        String bookTitle,
        List<String> recentStories,
        String userMessage,
        int replyIndex,
        String priorSummary) {
      this(bookTitle, recentStories, userMessage, replyIndex, List.of(), priorSummary);
    }

    public Prompt {
      bookTitle = bookTitle == null ? "" : bookTitle;
      recentStories = recentStories == null ? List.of() : List.copyOf(recentStories);
      userMessage = userMessage == null ? "" : userMessage;
      memoryContext = memoryContext == null ? List.of() : List.copyOf(memoryContext);
      priorSummary = priorSummary == null ? "" : priorSummary;
    }
  }

  record Reply(String text, boolean fallback, String model) {

    public Reply {
      if (text == null || text.isBlank()) {
        throw new IllegalArgumentException("回复内容不能为空");
      }
    }

    public static Reply fallback(String text) {
      return new Reply(text, true, "fallback");
    }
  }
}
