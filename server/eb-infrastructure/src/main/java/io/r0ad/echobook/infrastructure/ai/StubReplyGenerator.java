package io.r0ad.echobook.infrastructure.ai;

import io.r0ad.echobook.domain.conversation.ReplyGenerator;
import java.util.List;

/** 无模型 key 时的确定性追问：引用最近一段讲述，不联网。 */
public class StubReplyGenerator implements ReplyGenerator {

  @Override
  public Reply generate(Prompt prompt) {
    String quote = prompt.recentStories().isEmpty() ? "" : quoteFrom(prompt.recentStories().get(0));
    String text;
    if (quote.isEmpty()) {
      text = "先从最早的一段讲起吧，你小时候住在哪里？";
    } else {
      text = "你提到的「" + quote + "」，当时是什么样子？";
    }
    return new Reply(text, false, "stub");
  }

  private static String quoteFrom(String content) {
    String stripped = content == null ? "" : content.strip();
    if (stripped.isEmpty()) {
      return "";
    }
    int start = Math.max(0, stripped.length() - 8);
    String tail = stripped.substring(start);
    while (!tail.isEmpty() && "，。！？、；：“”‘’…".indexOf(tail.charAt(tail.length() - 1)) >= 0) {
      tail = tail.substring(0, tail.length() - 1);
    }
    return tail.length() >= 2 ? tail : "";
  }
}
