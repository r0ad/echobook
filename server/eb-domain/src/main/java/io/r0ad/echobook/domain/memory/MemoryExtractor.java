package io.r0ad.echobook.domain.memory;

import java.util.List;

/** 记忆抽取端口；P1 用规则实现，后续可替换为 LLM 实现。 */
public interface MemoryExtractor {

  List<CandidateMemory> extract(ExtractionInput input);
}
