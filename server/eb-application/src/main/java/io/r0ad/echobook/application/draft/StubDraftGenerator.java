package io.r0ad.echobook.application.draft;

import io.r0ad.echobook.domain.draft.DraftGenerator;
import io.r0ad.echobook.domain.draft.GenerateDraftInput;
import io.r0ad.echobook.domain.draft.GeneratedDraft;
import io.r0ad.echobook.domain.draft.GeneratedParagraph;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/**
 * P1 的确定性成稿器：只重排原句，不改写、不补事实。
 *
 * <p>每段的 sourceQuote 直接取讲述原文的连续片段，保证可逐字回溯；
 * 待接模型时用同端口的实现替换，HTTP/领域契约不变。
 */
public class StubDraftGenerator implements DraftGenerator {

  static final int MAX_PARAGRAPHS = 5;
  static final int TITLE_MAX_CHARS = 14;
  private static final String SENTENCE_ENDS = "。！？!?；;\n";
  private static final Set<String> EMPTY_OPENERS = Set.of(
      "你好", "您好", "嗨", "哈喽", "哈啰", "喂", "在吗", "早", "早上好", "晚上好",
      "嗯", "哦", "噢", "啊", "哎", "唉", "诶", "好", "好的", "行", "对", "是的",
      "hello", "hi");

  @Override
  public GeneratedDraft generate(GenerateDraftInput input) {
    List<Sentence> sentences = split(input.storyContent());
    if (sentences.isEmpty()) {
      throw new IllegalStateException("讲述里没有可用句子");
    }
    String title = titleOf(sentences);
    int paragraphCount = Math.min(MAX_PARAGRAPHS, sentences.size());
    int perParagraph = (int) Math.ceil((double) sentences.size() / paragraphCount);

    List<GeneratedParagraph> paragraphs = new ArrayList<>();
    for (int start = 0; start < sentences.size(); start += perParagraph) {
      int end = Math.min(sentences.size(), start + perParagraph);
      paragraphs.add(paragraphOf(input.storyContent(), sentences.subList(start, end)));
      if (paragraphs.size() == MAX_PARAGRAPHS) {
        break;
      }
    }
    return new GeneratedDraft(title, paragraphs);
  }

  private GeneratedParagraph paragraphOf(String content, List<Sentence> group) {
    StringBuilder text = new StringBuilder();
    for (Sentence sentence : group) {
      String bare = stripEnd(sentence.text());
      if (bare.isEmpty()) {
        continue;
      }
      if (text.length() > 0) {
        text.append('，');
      }
      text.append(bare);
    }
    if (text.length() == 0) {
      text.append(stripEnd(group.get(0).text()));
    }
    text.append('。');
    String quote = content.substring(group.get(0).start(), group.get(group.size() - 1).end());
    return new GeneratedParagraph(text.toString(), quote, false);
  }

  private String titleOf(List<Sentence> sentences) {
    for (Sentence sentence : sentences) {
      String bare = stripEnd(sentence.text());
      if (bare.isEmpty() || EMPTY_OPENERS.contains(bare.toLowerCase(Locale.ROOT))) {
        continue;
      }
      return bare.length() <= TITLE_MAX_CHARS ? bare : bare.substring(0, TITLE_MAX_CHARS);
    }
    return "一段往事";
  }

  private String stripEnd(String raw) {
    int end = raw.length();
    while (end > 0 && SENTENCE_ENDS.indexOf(raw.charAt(end - 1)) >= 0) {
      end--;
    }
    return raw.substring(0, end).strip();
  }

  private List<Sentence> split(String content) {
    List<Sentence> sentences = new ArrayList<>();
    int start = -1;
    for (int i = 0; i < content.length(); i++) {
      char c = content.charAt(i);
      if (start < 0 && !Character.isWhitespace(c)) {
        start = i;
      }
      if (SENTENCE_ENDS.indexOf(c) >= 0) {
        if (start >= 0) {
          addIfUsable(sentences, content, start, i + 1);
        }
        start = -1;
      }
    }
    if (start >= 0) {
      addIfUsable(sentences, content, start, content.length());
    }
    return sentences;
  }

  private void addIfUsable(List<Sentence> sentences, String content, int start, int end) {
    String raw = content.substring(start, end).strip();
    if (!stripEnd(raw).isEmpty()) {
      sentences.add(new Sentence(raw, start, end));
    }
  }

  private record Sentence(String text, int start, int end) {}
}
