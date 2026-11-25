package io.r0ad.echobook.domain.draft;

import java.util.Objects;

public record GeneratedParagraph(String text, String sourceQuote, boolean needsConfirmation) {

  public GeneratedParagraph {
    text = text == null ? "" : text.strip();
    sourceQuote = sourceQuote == null ? "" : sourceQuote.strip();
    if (text.isEmpty()) {
      throw new IllegalArgumentException("生成段落正文不能为空");
    }
    if (sourceQuote.isEmpty()) {
      throw new IllegalArgumentException("生成段落必须带原文出处");
    }
  }
}
