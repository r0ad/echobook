package io.r0ad.echobook.application.memory;

import io.r0ad.echobook.domain.memory.CandidateMemory;
import io.r0ad.echobook.domain.memory.ExtractionInput;
import io.r0ad.echobook.domain.memory.MemoryExtractor;
import io.r0ad.echobook.domain.memory.MemoryType;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * 确定性规则抽取：亲属词 → PERSON，地点后缀 → PLACE。
 *
 * <p>P1 用它保证 E2E 可重复；LLM 抽取后续通过实现同一端口替换，规格不变。
 */
public class RuleBasedMemoryExtractor implements MemoryExtractor {

  static final int MAX_CANDIDATES = 20;
  private static final int MAX_PLACE_PREFIX = 8;
  private static final int MIN_PLACE_PREFIX = 2;

  private static final List<String> RELATIONS = List.of(
      "父亲", "母亲", "爸爸", "妈妈", "爷爷", "奶奶", "外公", "外婆",
      "哥哥", "姐姐", "弟弟", "妹妹", "妻子", "丈夫", "儿子", "女儿");

  private static final List<String> PLACE_SUFFIXES = List.of(
      "电影院", "公园", "学校", "医院", "车站", "村", "镇", "厂", "店", "馆",
      "山", "河", "湖", "街", "路", "巷");

  private static final Set<Character> PREFIX_STOPS = Set.of(
      '去', '到', '在', '从', '来', '往', '的', '了', '是', '带', '和', '跟', '给',
      '上', '下', '里', '外', '看', '吃', '住', '回', '又', '也', '都', '就', '很',
      '最', '与', '及', '把', '被', '让', '对', '为', '向', '过', '着', '得', '地');

  @Override
  public List<CandidateMemory> extract(ExtractionInput input) {
    Map<String, CandidateMemory> byKey = new LinkedHashMap<>();
    for (String sentence : sentences(input.storyContent())) {
      String quote = stripTrailingPunctuation(sentence);
      if (quote.isEmpty()) {
        continue;
      }
      collectRelations(quote, byKey);
      collectBirthplace(quote, byKey);
      collectPlaces(quote, byKey);
      collectBirthYear(quote, byKey);
    }
    return new ArrayList<>(byKey.values()).subList(0, Math.min(MAX_CANDIDATES, byKey.size()));
  }

  private void collectRelations(String sentence, Map<String, CandidateMemory> byKey) {
    for (String relation : RELATIONS) {
      if (sentence.contains(relation)) {
        String name = matchName(sentence, relation);
        if (name != null) {
          put(byKey, new CandidateMemory(MemoryType.PERSON, name, relation, sentence));
        } else {
          put(byKey, new CandidateMemory(MemoryType.PERSON, relation, sentence));
        }
      }
    }
  }

  /** 仅识别明确的「父亲叫/名叫张伟」句式为人物姓名，避免把「父亲是工人」误当姓名。 */
  private static String matchName(String sentence, String relation) {
    Matcher matcher = Pattern.compile(Pattern.quote(relation) + "(?:名叫|叫)([\\u4e00-\\u9fa5]{2,4})")
        .matcher(sentence);
    return matcher.find() ? matcher.group(1) : null;
  }

  private void collectPlaces(String sentence, Map<String, CandidateMemory> byKey) {
    for (String suffix : PLACE_SUFFIXES) {
      int from = 0;
      while (true) {
        int at = sentence.indexOf(suffix, from);
        if (at < 0) {
          break;
        }
        String prefix = prefixBefore(sentence, at);
        if (prefix.length() >= MIN_PLACE_PREFIX) {
          String value = prefix + suffix;
          if (value.length() <= 20) {
            CandidateMemory birthplace = byKey.get(MemoryType.PLACE + "|出生地");
            if (birthplace != null && birthplace.value().equals(value)) {
              from = at + suffix.length();
              continue;
            }
            put(byKey, new CandidateMemory(MemoryType.PLACE, value, sentence));
          }
        }
        from = at + suffix.length();
      }
    }
  }

  private static String prefixBefore(String sentence, int suffixStart) {
    StringBuilder prefix = new StringBuilder();
    int i = suffixStart - 1;
    while (i >= 0 && prefix.length() < MAX_PLACE_PREFIX) {
      char c = sentence.charAt(i);
      if (Character.isWhitespace(c) || PREFIX_STOPS.contains(c)) {
        break;
      }
      if (c == '，' || c == '。' || c == '、' || c == '；' || c == '！' || c == '？') {
        break;
      }
      prefix.insert(0, c);
      i--;
    }
    return prefix.toString();
  }

  /** 「1958年出生 / 出生在1958年 / 出生于1958年 / 出生年份是1958年」→ 稳定槽位「出生年份」。 */
  private void collectBirthYear(String sentence, Map<String, CandidateMemory> byKey) {
    Matcher matcher = Pattern.compile(
        "(?:(\\d{4})年出生|出生(?:于|在)?\\s*(\\d{4})年?|出生年份(?:是|为)\\s*(\\d{4})年?)")
        .matcher(sentence);
    if (matcher.find()) {
      String year = matcher.group(1) != null ? matcher.group(1)
          : matcher.group(2) != null ? matcher.group(2) : matcher.group(3);
      if (year != null) {
        put(byKey, new CandidateMemory(MemoryType.EVENT, year + "年", "出生年份", sentence));
      }
    }
  }

  /** 「出生在杭州 / 老家在北京」等 → 稳定槽位「出生地」，使不同讲述中的出生地冲突可被发现。 */
  private void collectBirthplace(String sentence, Map<String, CandidateMemory> byKey) {
    Matcher matcher = Pattern.compile(
        "(?:出生在|出生于|出生地是|老家在|家乡在)([\\u4e00-\\u9fa5]{2,8}?)(?=的|[，。！？；]|$)")
        .matcher(sentence);
    if (matcher.find()) {
      put(byKey, new CandidateMemory(MemoryType.PLACE, matcher.group(1), "出生地", sentence));
    }
  }

  private static void put(Map<String, CandidateMemory> byKey, CandidateMemory candidate) {
    byKey.putIfAbsent(candidate.type() + "|" + candidate.normalizedValue(), candidate);
  }

  private static List<String> sentences(String content) {
    String[] parts = content.split("(?<=[。！？!?；;\\n])");
    List<String> result = new ArrayList<>(parts.length);
    for (String part : parts) {
      if (!part.isBlank()) {
        result.add(part.strip());
      }
    }
    return result;
  }

  private static String stripTrailingPunctuation(String sentence) {
    int end = sentence.length();
    while (end > 0) {
      char c = sentence.charAt(end - 1);
      if (c == '。' || c == '！' || c == '？' || c == '!' || c == '?' || c == '；'
          || c == ';' || c == '，' || c == ',' || Character.isWhitespace(c)) {
        end--;
      } else {
        break;
      }
    }
    return sentence.substring(0, end).strip();
  }
}
