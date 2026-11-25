package io.r0ad.echobook.domain.memory;

/** 一次抽取的输入：书名用于后续 LLM 提示词，本切片的规则抽取只用正文。 */
public record ExtractionInput(String bookTitle, String storyContent) {

  public ExtractionInput {
    bookTitle = bookTitle == null ? "" : bookTitle.strip();
    if (storyContent == null || storyContent.isBlank()) {
      throw new IllegalArgumentException("讲述正文不能为空");
    }
  }
}
