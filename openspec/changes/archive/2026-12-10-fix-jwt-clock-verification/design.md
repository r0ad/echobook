# Design

## Context

- `JjwtTokenService` 构造时接收 `Clock`；`issue()` 用 `Instant.now(clock)` 设置 `iat` 与 `exp`。
- `verify()` 调用 JJWT `parseSignedClaims()`，未注入时钟，JJWT 默认用系统时钟校验 `exp` / `nbf`。
- `AuthAdaptersTest` 把时钟固定在 `2026-12-01`，TTL 7 天；从 2026-12-09 起真实系统时间已超出 `exp`，测试必然失败。
- 动机见 `proposal.md` 的 Why。

## Goals / Non-Goals

**Goals:**

- 让签发与校验共享同一时间源，时间相关测试可与真实日历解耦。
- 生产行为保持不变（仍使用系统时钟）。

**Non-Goals:**

- 不处理运行态 `DEEPSEEK_API_KEY` / `ECHOBOOK_LLM_*` 的配置接入。
- 不修正 `/api/v1/meta` 的 AI 状态判定。
- 不修改 TTL、错误码、接口契约，不引入 token 撤销或刷新机制。

## Decisions

1. 在 `verify()` 的解析器上注入基于服务的 `Clock` 适配器：`.clock(() -> Date.from(Instant.now(clock)))`。
   - 理由：JJWT 0.12.6 原生支持 clock 注入；签发与校验各用同一个 `clock`，改动最小且语义对称。
   - 备选：测试改用系统当前时间签发（`Instant.now()`）。拒绝原因：只掩盖症状，服务仍忽略注入时钟，其他固定时钟用例未来仍会漂移。
   - 备选：解析后自行比较 `exp` 与 `clock`。拒绝原因：重复 JJWT 的校验逻辑，且 `nbf` / `iat` 仍走系统时钟，口径不一致。
2. 回归测试沿用 `NOW = 2026-12-01`，新增“固定时钟 +1 天通过、+8 天拒绝”两条用例。
   - 理由：直接覆盖规格中的两个场景，同时证明结果与真实日期无关。

## Risks / Trade-offs

- [JJWT clock 适配器签名不匹配] → 编译期即暴露；使用 `io.jsonwebtoken.Clock` 的 `Date now()` 实现。
- [生产时钟行为变化] → 生产由 `ApplicationConfig` 注入 `Clock.systemUTC()`，与 JJWT 默认系统时钟一致，对外行为不变。
- [影响其他 JWT 路径] → 全仓只有 `JjwtTokenService` 负责解析 token，影响面收敛。

## Migration Plan

无需数据或配置迁移；合并后 `./mvnw -B verify` 恢复全绿。

## Open Questions

无。
