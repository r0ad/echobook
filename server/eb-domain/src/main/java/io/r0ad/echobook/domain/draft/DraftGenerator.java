package io.r0ad.echobook.domain.draft;

/** 成稿生成端口：P1 用确定性 stub；后续可替换为模型实现，不改契约。 */
public interface DraftGenerator {

  GeneratedDraft generate(GenerateDraftInput input);
}
