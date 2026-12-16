package io.r0ad.echobook.domain.draft;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * 确定性事实抽取与原文依据判定：零依赖、零模型调用。规则保持保守，
 * {@link FactStatus#SUPPORTED} 只表示字面有据，不说客观事实已证实。
 */
public final class FactChecker {

  private static final int MAX_EVIDENCE_LENGTH = 120;
  private static final String NOT_HAN_OR_STOP =
      "[^\\s去在了到从和与的带有是着，。！？、；：]";

  private static final Pattern YEAR =
      Pattern.compile("(?:[0-9０-９]{4}|[〇零○一二三四五六七八九]{4})\\s*年");
  private static final Pattern DATE =
      Pattern.compile("(?:[0-9０-９]{1,2}|[一二三四五六七八九十]{1,3})\\s*月\\s*(?:[0-9０-９]{1,2}|[一二三四五六七八九十]{1,3})\\s*[日号]");
  private static final Pattern NUMBER =
      Pattern.compile("(?:[0-9０-９]+(?:\\.[0-9０-９]+)?|[一二两三四五六七八九十百千万零〇]+)\\s*(?:个|只|条|次|天|年|月|日|岁|里|公里|米|斤|元|块钱|口|间|家|位|张|本|辆|件|座|层|小时|分钟|块)");
  private static final Pattern PERSON_TITLE =
      Pattern.compile("(?:[赵钱孙李周吴郑王冯陈褚卫蒋沈韩杨朱秦尤许何吕施张孔曹严华金魏陶姜]|小[\\u4e00-\\u9fa5]|老[\\u4e00-\\u9fa5])[\\u4e00-\\u9fa5]{0,2}(?:老师|先生|女士|阿姨|叔叔|伯伯|奶奶|爷爷|师傅|医生|工程师|同志|大爷|大娘)");
  private static final Pattern PERSON_NAME =
      Pattern.compile("[赵钱孙李周吴郑王冯陈褚卫蒋沈韩杨朱秦尤许何吕施张孔曹严华金魏陶姜][\\u4e00-\\u9fa5]{1,2}(?=说|讲|是|在|和|与|的|去|来|给|把|被|陪|带|看|买|借|问|笑|哭|走|坐|住|上班)");
  private static final String PLACE =
      "(?:北京|上海|天津|重庆|南京|杭州|成都|广州|深圳|武汉|西安|苏州|长沙|郑州|青岛|济南|沈阳|大连|厦门|福州|昆明|贵阳|南宁|合肥|石家庄|太原|长春|哈尔滨|南昌|兰州|海口|银川|西宁|乌鲁木齐|拉萨|呼和浩特|香港|澳门|台北|山东|山西|河南|河北|湖南|湖北|广东|广西|江苏|浙江|安徽|福建|江西|四川|贵州|云南|陕西|甘肃|青海|辽宁|吉林|黑龙江|内蒙古|宁夏|新疆|西藏|海南|台湾)"
          + "|"
          + NOT_HAN_OR_STOP
          + "{1,4}(?:省|市|县|镇|村|路|街|巷|胡同|电影院|公园|医院|学校|大学|中学|小学|车站|火车站|广场|饭店|旅馆|宾馆|小区|大厦)";
  private static final Pattern PLACE_PATTERN = Pattern.compile(PLACE);
  private static final Pattern ORGANIZATION =
      Pattern.compile(NOT_HAN_OR_STOP + "{1,5}(?:公司|集团|机械厂|工厂|厂|银行|派出所|研究院|协会|合作社|委员会|政府|单位)");
  private static final Pattern HAN_NUMERAL_RUN = Pattern.compile("[〇零○一二两三四五六七八九十百千万]+");

  private FactChecker() {}

  /** 按 YEAR → DATE → NUMBER → PERSON → PLACE → ORGANIZATION 的固定顺序抽取并判定。 */
  public static List<ExtractedFact> check(String paragraphText, String storyContent) {
    String paragraph = clean(paragraphText);
    String source = storyContent == null ? "" : storyContent;
    List<ExtractedFact> result = new ArrayList<>();
    Map<String, Boolean> seen = new LinkedHashMap<>();
    List<int[]> claimedSpans = new ArrayList<>();
    if (!paragraph.isEmpty()) {
      collect(YEAR, FactType.YEAR, paragraph, source, result, seen, claimedSpans);
      collect(DATE, FactType.DATE, paragraph, source, result, seen, claimedSpans);
      collect(NUMBER, FactType.NUMBER, paragraph, source, result, seen, claimedSpans);
      collect(PERSON_TITLE, FactType.PERSON, paragraph, source, result, seen, claimedSpans);
      collect(PERSON_NAME, FactType.PERSON, paragraph, source, result, seen, claimedSpans);
      collect(PLACE_PATTERN, FactType.PLACE, paragraph, source, result, seen, claimedSpans);
      collect(ORGANIZATION, FactType.ORGANIZATION, paragraph, source, result, seen, claimedSpans);
      if (result.isEmpty() && !isVerbatim(paragraph, source)) {
        add(
            result,
            seen,
            new ExtractedFact(
                FactType.STATEMENT,
                truncate(paragraph, 80),
                FactStatus.UNSUPPORTED,
                "讲述原文中未找到整段对应表述"));
      }
    }
    return List.copyOf(result);
  }

  /** 正文去除待确认标记与首尾空白后，是否逐字出现在讲述原文中。 */
  public static boolean isVerbatim(String paragraphText, String storyContent) {
    String paragraph = clean(paragraphText);
    return !paragraph.isEmpty() && storyContent != null && storyContent.contains(paragraph);
  }

  private static void collect(
      Pattern pattern,
      FactType type,
      String paragraph,
      String source,
      List<ExtractedFact> result,
      Map<String, Boolean> seen,
      List<int[]> claimedSpans) {
    Matcher matcher = pattern.matcher(paragraph);
    while (matcher.find()) {
      String value = matcher.group().strip().replaceAll("\\s+", "");
      if (value.isEmpty()) {
        continue;
      }
      if (type == FactType.NUMBER && overlaps(claimedSpans, matcher.start(), matcher.end())) {
        continue;
      }
      if (type == FactType.YEAR || type == FactType.DATE) {
        claimedSpans.add(new int[] {matcher.start(), matcher.end()});
      }
      String evidence = findEvidence(value, source);
      FactStatus status = evidence == null ? FactStatus.UNSUPPORTED : FactStatus.SUPPORTED;
      add(
          result,
          seen,
          new ExtractedFact(
              type,
              value,
              status,
              status == FactStatus.SUPPORTED ? evidence : "讲述原文中未找到「" + value + "」的依据"));
    }
  }

  private static void add(
      List<ExtractedFact> result, Map<String, Boolean> seen, ExtractedFact fact) {
    String key = fact.type().name() + "\u0000" + fact.value();
    if (seen.putIfAbsent(key, Boolean.TRUE) == null) {
      result.add(fact);
    }
  }

  private static boolean overlaps(List<int[]> spans, int start, int end) {
    for (int[] span : spans) {
      if (start < span[1] && end > span[0]) {
        return true;
      }
    }
    return false;
  }

  private static String findEvidence(String value, String source) {
    if (source.isBlank()) {
      return null;
    }
    int index = source.indexOf(value);
    if (index >= 0) {
      return window(source, index, value.length());
    }
    String normalizedValue = normalizeDigits(value);
    String normalizedSource = normalizeDigits(source);
    if (normalizedValue.isBlank()) {
      return null;
    }
    int normalizedIndex = normalizedSource.indexOf(normalizedValue);
    if (normalizedIndex < 0) {
      return null;
    }
    int approx = Math.min(indexInOriginal(normalizedSource, normalizedIndex), Math.max(0, source.length() - 1));
    return window(source, approx, Math.min(value.length(), Math.max(1, source.length() - approx)));
  }

  private static int indexInOriginal(String normalizedSource, int normalizedIndex) {
    // 规范化会把中文数字串变长或变短；证据片段按规范化索引近似映射回原文，
    // 保证是原文的连续子串即可。
    return Math.min(normalizedIndex, Math.max(0, normalizedSource.length() - 1));
  }

  private static String window(String source, int index, int length) {
    int start = Math.max(0, index - 10);
    int end = Math.min(source.length(), Math.max(index + length, index + 1) + 20);
    if (end - start > MAX_EVIDENCE_LENGTH) {
      end = Math.min(source.length(), start + MAX_EVIDENCE_LENGTH);
    }
    return source.substring(start, end).strip();
  }

  private static String clean(String text) {
    if (text == null) {
      return "";
    }
    String cleaned = text.strip();
    while (cleaned.endsWith(DraftParagraph.CONFIRMATION_MARK)) {
      cleaned = cleaned.substring(0, cleaned.length() - DraftParagraph.CONFIRMATION_MARK.length()).stripTrailing();
    }
    return cleaned.strip();
  }

  private static String truncate(String text, int max) {
    return text.length() <= max ? text : text.substring(0, max);
  }

  /** 全角转半角并把中文数字串规范成阿拉伯数字，便于字面等价比较。 */
  static String normalizeDigits(String input) {
    if (input == null) {
      return "";
    }
    StringBuilder halfWidth = new StringBuilder(input.length());
    for (int i = 0; i < input.length(); i++) {
      char c = input.charAt(i);
      if (c >= '０' && c <= '９') {
        halfWidth.append((char) ('0' + (c - '０')));
      } else {
        halfWidth.append(c);
      }
    }
    Matcher matcher = HAN_NUMERAL_RUN.matcher(halfWidth.toString());
    StringBuilder normalized = new StringBuilder();
    while (matcher.find()) {
      long number = parseChineseNumber(matcher.group());
      matcher.appendReplacement(normalized, Matcher.quoteReplacement(Long.toString(number)));
    }
    matcher.appendTail(normalized);
    return normalized.toString();
  }

  private static long parseChineseNumber(String text) {
    boolean pureDigits = true;
    for (int i = 0; i < text.length(); i++) {
      if (digit(text.charAt(i)) < 0) {
        pureDigits = false;
        break;
      }
    }
    if (pureDigits) {
      StringBuilder value = new StringBuilder();
      for (int i = 0; i < text.length(); i++) {
        value.append(digit(text.charAt(i)));
      }
      return Long.parseLong(value.toString());
    }
    long total = 0;
    long section = 0;
    long number = 0;
    for (int i = 0; i < text.length(); i++) {
      char c = text.charAt(i);
      int digit = digit(c);
      if (digit >= 0) {
        number = digit;
      } else if (c == '十' || c == '百' || c == '千') {
        long unit = c == '十' ? 10 : c == '百' ? 100 : 1000;
        section += (number == 0 ? 1 : number) * unit;
        number = 0;
      } else if (c == '万') {
        total += (section + number) * 10000;
        section = 0;
        number = 0;
      }
    }
    return total + section + number;
  }

  private static int digit(char c) {
    return switch (c) {
      case '〇', '零', '○' -> 0;
      case '一' -> 1;
      case '二', '两' -> 2;
      case '三' -> 3;
      case '四' -> 4;
      case '五' -> 5;
      case '六' -> 6;
      case '七' -> 7;
      case '八' -> 8;
      case '九' -> 9;
      default -> -1;
    };
  }
}
