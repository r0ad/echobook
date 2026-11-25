package io.r0ad.echobook.application.outline;

import io.r0ad.echobook.domain.outline.OutlineGenerator;
import io.r0ad.echobook.domain.outline.GeneratedOutline;
import io.r0ad.echobook.domain.outline.OutlineGenerationInput;
import io.r0ad.echobook.domain.outline.OutlineTheme;
import io.r0ad.echobook.domain.outline.StoryThemeAssignment;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * P1 确定性归类：关键词命中数最多的主题胜出；同分取主题固定顺序靠前者；零命中归入未归类。
 * 多标签/embedding/LLM 投票留到后续切片。
 */
public class KeywordOutlineThemeClassifier implements OutlineGenerator {

  private static final Map<OutlineTheme, List<String>> KEYWORDS = keywords();

  private static Map<OutlineTheme, List<String>> keywords() {
    Map<OutlineTheme, List<String>> map = new LinkedHashMap<>();
    map.put(OutlineTheme.HOMELAND, List.of("老家", "故乡", "村子", "村口", "祖屋", "祠堂", "祖坟", "乡亲", "山路", "田野"));
    map.put(OutlineTheme.CHILDHOOD, List.of("小时候", "童年", "儿时", "玩伴", "压岁钱", "放牛", "捉鱼", "弹珠", "过年"));
    map.put(OutlineTheme.PARENTS, List.of("父亲", "母亲", "爸妈", "爸爸", "妈妈", "爹", "娘", "爷爷", "奶奶", "外公", "外婆"));
    map.put(OutlineTheme.SCHOOLING, List.of("上学", "小学", "中学", "高中", "大学", "老师", "同学", "课堂", "考试", "毕业", "书包", "课本", "班主任"));
    map.put(OutlineTheme.YOUTH, List.of("青春", "年轻", "初恋", "恋爱", "十八岁", "二十岁", "下乡", "知青", "参军", "部队"));
    map.put(OutlineTheme.MARRIAGE, List.of("结婚", "成家", "婚礼", "嫁", "娶", "爱人", "妻子", "丈夫", "老伴", "相亲", "彩礼"));
    map.put(OutlineTheme.PARENTHOOD, List.of("孩子", "儿子", "女儿", "出生", "怀孕", "带娃", "育儿", "满月", "周岁", "为人父母"));
    map.put(OutlineTheme.CAREER, List.of("工作", "上班", "厂里", "进厂", "单位", "师傅", "升职", "下岗", "创业", "生意", "开店", "同事", "领导", "工资"));
    map.put(OutlineTheme.ERA, List.of("时代", "年代", "改革开放", "粮票", "布票", "上山下乡", "文革", "公社", "包产到户", "九十年代", "八十年代"));
    map.put(OutlineTheme.LOVED_ONES, List.of("故人", "去世", "葬礼", "怀念", "老友", "战友", "故去", "离世", "追悼"));
    map.put(OutlineTheme.CRAFT, List.of("手艺", "木匠", "裁缝", "厨师", "编织", "打铁", "泥瓦", "绣", "酿酒", "种地", "庄稼", "农活"));
    map.put(OutlineTheme.FAMILY_VALUES, List.of("家训", "规矩", "做人", "家训", "老人说", "不能忘", "传下来", "家风", "本分"));
    return Map.copyOf(map);
  }

  public OutlineTheme classify(String content) {
    if (content == null || content.isBlank()) {
      return OutlineTheme.UNSORTED;
    }
    String text = content.toLowerCase();
    OutlineTheme best = OutlineTheme.UNSORTED;
    int bestHits = 0;
    for (OutlineTheme theme : OutlineTheme.ordered()) {
      int hits = 0;
      for (String keyword : KEYWORDS.getOrDefault(theme, List.of())) {
        int from = 0;
        int index;
        while ((index = text.indexOf(keyword, from)) >= 0) {
          hits++;
          from = index + keyword.length();
        }
      }
      if (hits > bestHits) {
        best = theme;
        bestHits = hits;
      }
    }
    return best;
  }

  @Override
  public GeneratedOutline generate(OutlineGenerationInput input) {
    List<StoryThemeAssignment> assignments = new ArrayList<>();
    for (var story : input.stories()) {
      OutlineTheme theme = classify(story.content());
      if (theme != OutlineTheme.UNSORTED) {
        assignments.add(new StoryThemeAssignment(story.id(), theme));
      }
    }
    return new GeneratedOutline(assignments);
  }
}
