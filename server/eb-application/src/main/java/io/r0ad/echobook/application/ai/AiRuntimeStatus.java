package io.r0ad.echobook.application.ai;

/** 对外报告 AI 运行时是否可用及当前模型，由基础设施层按真实装配配置实现。 */
public interface AiRuntimeStatus {

  boolean usable();

  String model();
}
