# AGENTS.md — 回声册（EchoBook）AI 开发流程

> **读者**：在本仓库工作的 AI 代理（DSH / Claude Code / Codex / Cursor 等）与人类贡献者。
> **优先级**：用户当轮明确指令 > 本文件 > Superpowers 技能 > 模型默认习惯。
> **当前阶段**：P0 骨架 + 六个 P1 切片 + 全链 E2E + 桌面/Web 界面（统一设计系统重做）+ 邮箱密码登录已落地（2026-11-25）。`server/` 可构建、可启动，199 个测试通过（另有真实 LLM 冒烟默认排除：追问/成稿/记忆三条链路与全链各 1 条）；`app/` 是 Vue 3 + Element Plus 界面，已接后端并跑通 建书 → 讲述/照片 → 会话（SSE）→ 记忆 → 成稿 → 目录 → PDF，Playwright 从界面走同一条链，窄屏另有 Vant 底部导航与 390px 移动用例；Tauri 桌面壳已 `cargo check`，Windows NSIS/MSI 安装包已构建；桌面启动写 `%LOCALAPPDATA%\EchoBook\logs\startup.log`（失败回退 TEMP）并在 `setup ok` 时确认启动成功，打包默认连 `127.0.0.1:18080`；Android debug APK 已构建并用 aapt2 校验（`cn.echobook.app`/0.1.0/minSdk 24），并在 x86_64 模拟器实测书架加载（debug 允许明文 HTTP，release 不放开）；Android release AAB 已用临时证书签名并通过 `jarsigner` 校验（签名材料只读环境变量，正式签名走 CI secret）；iOS 配置有 `scripts/check_ios_config.sh` 校验，构建需 macOS，未验证。
> **一句话**：**OpenSpec 决定「做什么、算做完」；Superpowers 决定「怎么想、怎么建、怎么验」。**

---

## 0. 每次会话先读什么

按顺序读，不要凭记忆：

1. `README.md` — 项目定位、P1 范围、部署形态、文档索引。
2. `docs/02-产品设计文案-PRD.md` — 角色、旅程、FR、页面、指标。
3. 与本次任务相关的专题文档：`docs/03`（架构）、`docs/04`（数据/API）、`docs/05`（AI）、`docs/06`（印刷）、`docs/07`（合规）、`docs/13`（记忆/会话）、`docs/14`（书籍整理）。
4. `ROADMAP.md` — 当前里程碑与出口标准。
5. 若已有进行中的 OpenSpec change：`openspec list --json`，再读该 change 的 `proposal.md` / `specs/` / `design.md` / `tasks.md`。

**文档即规格。** 代码、测试、文案与文档冲突时：先判断哪边是对的；要改行为，先改 OpenSpec 规格，再改代码。不要在实现里“顺手”改需求。

---

## 1. 铁律（违反即停）

1. **任何会改动文件的活，先走 OpenSpec。** 不允许“先写代码，回头补规格”。
2. **OpenSpec 的 propose 阶段只做规划。** 写完 `proposal / specs / design / tasks` 就停，等用户批准；批准前不写产品代码、不装依赖、不脚手架。
3. **没有批准的计划不执行；没有新鲜验证证据不宣称完成。** 禁止 “should pass / 应该没问题 / 大致完成”。
4. **一个 change = 一个分支 = 一个 worktree。** 不在 `main` 上直接开发；不在同一分支并行做两个 change。
5. **规格是唯一事实来源。** `openspec/specs/**` 只能由 `openspec archive` 更新，禁止手改。
6. **TDD 是每任务的闸门。** 先写失败测试、亲眼看它失败，再写最小实现让它通过；不许“测试稍后补”。
7. **项目硬约束不可绕过**：四端（Android/iOS/macOS/Windows）、Tauri 2、Vue 3、Java 17；Java 根包与 Maven groupId 固定为 `io.r0ad.echobook`；开源非商业；Docker 优先/云 API 兜底；AI 不许编。
8. **新依赖先查许可证。** 触碰红线表的依赖一律不加（见 §8.3）。
9. **不确定的事实写 `unknown` 并说明原因**，不要填空、不要猜。AI 生成内容必须能点回原文。
10. **不做商业功能**：不写订阅、付费墙、商业授权、open-core 文案；支付/印刷只作为“第三方托管可选”出现。

---

## 2. 两个体系怎么分工

| 问题 | 用哪个 | 产物 |
|---|---|---|
| 我们到底要做什么？为什么？ | Superpowers `brainstorming` | `docs/superpowers/specs/YYYY-MM-DD-<topic>-design.md`（探索性，非规范） |
| 系统必须表现出什么行为？验收标准？ | OpenSpec `openspec-propose` | `openspec/changes/<id>/proposal.md` + `specs/**/spec.md`（**规范**） |
| 技术上怎么做？取舍与风险？ | OpenSpec `design.md` + Superpowers `writing-plans` | 设计决策 + `docs/superpowers/plans/...`（执行视图） |
| 有哪些任务、做到哪了？ | OpenSpec `tasks.md` | 可勾选清单（**进度记录**） |
| 怎么实现、怎么保证质量？ | `openspec-apply-change` + `test-driven-development` | 代码 + 测试 + commit |
| 做完了吗？能合吗？ | `verification-before-completion` + `requesting-code-review` | 命令输出 + 评审结论 |
| 怎么收尾、归档？ | `openspec-archive-change` + `finishing-a-development-branch` | 归档目录 + 合并/PR/保留 |

**去重原则**：规范文本只写一遍。`proposal/specs` 是权威；`design.md` 解释“为什么这样实现”；plan 只写“哪个文件、什么接口、什么测试、什么命令”，不复述需求。冲突时以 specs 为准，改 plan 或改 specs，不允许两边各说各话。

---

## 3. 目录与工件

```text
openspec/
  config.yaml                     # 项目上下文（openspec init 生成）
  specs/<capability>/spec.md      # 主规格（归档时更新，禁止手改）
  changes/<change-id>/
    proposal.md                   # 为什么做、做什么、不做什么、影响面
    design.md                     # 技术方案、备选、风险、迁移
    tasks.md                      # 编号任务 + 验证命令
    specs/<capability>/spec.md    # 本 change 的 delta
  changes/archive/YYYY-MM-DD-<change-id>/

docs/superpowers/
  specs/YYYY-MM-DD-<topic>-design.md
  plans/YYYY-MM-DD-<change-id>.md

.worktrees/<change-id>/           # using-git-worktrees 创建
scripts/check_links.py            # 文档相对链接检查
```

> 实际路径以 `openspec status --change "<id>" --json` 返回的 `artifactPaths` / `changeRoot` 为准；不要凭习惯猜目录。

**capability 命名**（新建时沿用已有路径，没有就按这个粒度）：

```text
app-shell           四端壳、导航、更新
capture-text        文字/照片讲述、草稿、离线
conversation        会话、SSE、打断/重生成
memory              记忆抽取、确认、上下文包、检索
organization        主题归类、卷章编排、缺口、版本
book-render         排版、PDF 预检
print                POD、订单、二维码短链
provider            LLM/ASR/Embedding/TTS/S3 的协议与回退
auth                账号、成员、权限、邀请
```

---

## 4. 七步工作流

### Step 0 · 分流

| 请求类型 | 动作 |
|---|---|
| 纯问答、查文档、解释设计 | 直接回答，引用 `docs/` 的具体文件与章节；不改文件 |
| 文档修订、代码、脚手架、配置 | 进入 Step 1 |
| 线上事故 / 紧急修复 | 走 §9 的 hotfix 路径，仍然建 change |
| 只想头脑风暴、不落地 | 只做 Step 1，明确说“不建 change” |

### Step 1 · 想清楚（Superpowers `brainstorming`）

- 先读相关文档与代码，**不要问文档已经回答的问题**。
- 只问“答案会改变要建什么”的问题；能自己判断的，给出提案和理由。
- 给出 2–3 个方案与取舍，推荐一个；用户选定后写设计文档到 `docs/superpowers/specs/YYYY-MM-DD-<topic>-design.md`。
- **硬门禁**：设计文档未获用户批准，不得进入实现。小改动可以跳过 brainstorming，但必须在 proposal 里写一句“为何无需单独设计文档”。

### Step 2 · 立规格（OpenSpec `openspec-propose`）

**先确认根存在：**

```bash
openspec list --json
```

- 返回 `"root": null` → **停下**，请用户选择：`openspec init --tools dsh --language zh-CN --scope project`，或指定已有 store（`--store <id>`）。**绝不要手写 `openspec/` 目录，也不要让命令以副作用方式创建根。**
- 返回正常 root → 继续。

**创建并产出工件：**

```bash
openspec new change "<change-id>"
openspec status --change "<change-id>" --json
openspec instructions <artifact-id> --change "<change-id>" --json
```

- 按 `status` 的 `applyRequires` + `requires` 传递闭包，把**所有**必需工件建齐（通常是 proposal → specs → design → tasks）。
- 每个工件以 `instructions` 返回的 `template` 为结构、`resolvedOutputPath` 为落盘位置；`context/rules` 是给你的约束，**不要复制进文件**。
- 写完每个工件后重跑 `status` 确认；最后跑：

```bash
openspec validate "<change-id>" --strict
openspec status --change "<change-id>"
```

- **到此为止。** 向用户汇报 change 路径、工件清单、验收要点，然后等“apply/开始实现”的明确指令。

**spec delta 写法**（只写本 change 的增量，不重写整篇主规格）：

```markdown
## ADDED Requirements

### Requirement: 文字讲述可离线保存

系统 SHALL 在断网时把讲述草稿保存在本地，并在网络恢复后自动同步。

#### Scenario: 断网继续写

- **WHEN** 讲述者在无网络时输入并点击「写好了」
- **THEN** 草稿保存在本地，界面显示「先写着，网回来会自动保存」
- **AND** 联网后同一草稿同步到服务端，不产生重复条目
```

规则：用 SHALL/MUST 写可观测行为；每个 Requirement 至少一个 Scenario；Scenario 用 Given/When/Then；**不写实现细节、文件名、库名**。

**tasks.md 写法**：编号（`1.1`、`1.2`），每条 0.5–2 小时可完成，带可执行验证命令；禁止“完善错误处理”“补测试”这类无验收动作。

### Step 3 · 做计划（Superpowers `writing-plans`）

- 计划存 `docs/superpowers/plans/YYYY-MM-DD-<change-id>.md`，必须带标准头（Goal / Architecture / Tech Stack / **Spec** / Global Constraints / Review Focus）。
- `Spec` 指向 `openspec/changes/<id>/proposal.md` 与相关 `specs/`、`design.md`。
- 每个任务写清：Files（精确路径）、Interfaces（消费/产出签名）、TDD 步骤（写测试 → 跑失败 → 实现 → 跑通过 → commit）。
- **任务与 `tasks.md` 一一对应**；plan 是执行视图，不是第二份需求。
- 计划写完后请用户审阅并选择执行方式（Subagent-driven 或 Native/Inline），不要自行开跑。

### Step 4 · 隔离工作区（Superpowers `using-git-worktrees`）

- 分支：`change/<change-id>`；worktree：`.worktrees/<change-id>/`。
- 首次在新 worktree 里装依赖（`pnpm install` / `./mvnw -q -DskipTests package` 由任务需要决定）。
- **禁止在 `main` 直接实现。** 仓库若尚未 `git init`，先按 §11 初始化，再建分支。

### Step 5 · 执行（OpenSpec `openspec-apply-change` + `executing-plans` 或 `subagent-driven-development`）

**先加载 `test-driven-development`**，再开始第一个任务。

```bash
openspec status --change "<change-id>" --json
openspec instructions apply --change "<change-id>" --json
```

- 读 `contextFiles` 里的每个文件（proposal/specs/design/tasks），不要凭记忆。
- 逐任务执行：RED → GREEN → 重构 → commit；每个任务结束后把对应 `tasks.md` 的 `- [ ]` 改成 `- [x]`（用 CLI 返回的 `sourcePath` + `line` 定位），再重跑 `instructions apply` 确认进度变化。
- 执行方式：
  - **≥4 个任务、任务间只通过 Interfaces 交互** → `subagent-driven-development`（每任务新 subagent + 评审）。
  - **任务少、强耦合、需要连续上下文** → `executing-plans`（本会话内联执行 + 最后一次全分支评审）。
  - 可并行任务用 `dispatching-parallel-agents`，但**共享文件/接口的任务不得并行**。
- 记录裁决：计划与规格冲突、接口不一致、计划本身有错，写 `Ruling: <决定> — <理由> — <错了的代价>`；不许静默偏离。
- 暂停条件（只有这些）：不可逆/破坏性操作、安全敏感操作、worktree 之外的副作用（合并/推送/发布）、计划坏到每条路都是猜。

### Step 6 · 验证与评审

按顺序，全部有证据：

```bash
# 1) 规格完整性
openspec validate "<change-id>" --strict

# 2) 任务是否真的全完成
openspec status --change "<change-id>" --json

# 3) 项目测试（存在代码后）
cd server && ./mvnw -B verify
cd app && pnpm -r lint && pnpm -r test && pnpm -r build

# 4) 文档与配置门禁
python scripts/check_links.py
docker compose -f deploy/docker-compose.yml config >/dev/null
```

- 用 `requesting-code-review` 发起评审；收到意见后用 `receiving-code-review` 逐条核实（不盲从、不表演式同意）。
- 用 `verification-before-completion` 的闸门：**先跑命令、读输出、数失败数，再说话**。汇报里贴命令与结果（例如 `34/34 pass`），不贴“应该没问题”。
- 需求逐条对照 `specs/` 勾选；测试绿不等于需求满足。

### Step 7 · 归档与收尾

```bash
openspec archive "<change-id>" -y
```

- 确认 `openspec/specs/` 已更新、change 移入 `changes/archive/YYYY-MM-DD-<id>/`。
- 用 `finishing-a-development-branch`：先跑全量测试，再给用户三选一（本地合并 / 推送开 PR / 保留分支），**等待用户选择**；不擅自合并、不擅自删分支。
- 行为或范围有变化时，同步更新 `README.md`、`ROADMAP.md` 与相关 `docs/`（文档变更本身也要走 change）。

---

## 5. 变更命名、分支与提交

| 项 | 规范 | 示例 |
|---|---|---|
| change-id | kebab-case，动词开头 | `add-text-capture`、`fix-memory-conflict` |
| 分支 | `change/<change-id>` | `change/add-text-capture` |
| worktree | `.worktrees/<change-id>` | `.worktrees/add-text-capture` |
| commit | Conventional Commits，scope 用 change-id 或 capability | `feat(capture-text): save draft offline` |
| 文档提交 | `docs(<topic>): ...` | `docs(memory): clarify provenance rule` |
| 规格提交 | `spec(<change-id>): ...` | `spec(add-text-capture): add offline scenario` |
| PR 标题 | `<change-id>: <一句话>` | `add-text-capture: 文字讲述与离线草稿` |

一个 PR 只做一个 change。需要同时改两个 capability 时，先问是否拆成两个 change；确实耦合才合并，并在 proposal 写明。

### 5.1 版本控制与合并（每次 change 都执行）

- `main` 只接受合并提交，不直接在 `main` 上开发或提交（初始设计文档那次提交是历史例外）。
- **每完成一个任务就提交一次**，提交信息带任务编号：`feat(platform-foundation): 1.2 统一响应信封`；不要攒到最后一次提交。
- 全部任务完成、`./mvnw -B verify` 与文档检查通过后，按顺序执行：

```bash
git switch main
git merge --no-ff change/<change-id> -m "merge: <change-id>"
git worktree remove .worktrees/<change-id>
git switch main          # 确保最后停在 main
```

- 合并后勾选 `openspec/changes/<change-id>/tasks.md` 并提交；确认无遗漏后再由用户决定 `openspec archive`。
- **不 push、不打 tag、不动远端**，除非用户明确要求。
- 收尾汇报必须贴 `git log --oneline --graph -8` 与 `git status --short` 的真实输出。

---

## 6. 技能路由表

| 场景 | 技能（按顺序） |
|---|---|
| 新功能 / 行为变更 | `brainstorming` → `openspec-propose` → `writing-plans` |
| 开始实现 | `openspec-apply-change` → `test-driven-development` → `executing-plans` 或 `subagent-driven-development` |
| 修 bug | `systematic-debugging` →（需要时）`test-driven-development` |
| 改已有规格 | `openspec-update-change`（不直接改 `openspec/specs`） |
| 规格与实现对齐 | `openspec-sync-specs` |
| 归档 | `openspec-archive-change` |
| 探索方案、不落地 | `openspec-explore` |
| 大范围独立任务 | `dispatching-parallel-agents`（共享接口的除外） |
| 提交前自检 | `verification-before-completion` |
| 请求/接收评审 | `requesting-code-review` / `receiving-code-review` |
| 分支收尾 | `finishing-a-development-branch` |
| 写/改技能本身 | `writing-skills` |

**DSH 补充**：开工前用 `skill` 工具加载对应技能；独立子任务用 `subagent`；只有大规模扇出才用 `workflow`。技能不可用时要明确说“当前环境缺少 X 技能，我按等价手工清单执行”，并逐条写出清单，不许假装执行过。

---

## 7. 任务粒度与完成定义

**任务粒度**：最小“自带测试周期、值得独立评审”的单位。配置/脚手架/文档折进需要它的任务，不单独开任务。

**单个任务完成（缺一不可）**：

- [ ] 规格里对应行为已实现，不是“部分实现 + 以后补”
- [ ] 新测试先失败后通过，且本任务内实际跑过
- [ ] 全量相关测试通过（贴命令与结果）
- [ ] `tasks.md` 对应条目已勾选
- [ ] 有 `Ruling:` 的偏离都已记录
- [ ] commit 已打，信息符合 §5

**change 完成（归档前）**：

- [ ] `openspec validate --strict` 通过
- [ ] 所有 `tasks.md` 条目为 `[x]`
- [ ] 测试全绿、评审无 Critical/Important 未决
- [ ] 文档/README/ROADMAP 已同步
- [ ] 用户已选择合并/PR/保留

---

## 8. 本仓库质量门禁

### 8.1 文档阶段（现在就能跑）

```bash
python scripts/check_links.py        # 相对链接必须 0 坏链
python - <<'PY'
import glob, yaml
for f in glob.glob('.github/**/*.yml', recursive=True) + glob.glob('deploy/**/*.yml', recursive=True):
    yaml.safe_load(open(f, encoding='utf-8'))
print('yaml ok')
PY
```

### 8.2 代码阶段（server/app 出现后）

```bash
cd server && ./mvnw -B verify
cd app && pnpm -r lint && pnpm -r test && pnpm -r build
docker compose -f deploy/docker-compose.yml config >/dev/null
reuse lint            # SPDX 头与许可证
```

### 8.3 许可证红线（新增依赖前查）

**不得引入**：Redis 7.4+（RSAL/SSPL）、MinIO（AGPL 用于本项目边界）、XXL-JOB（GPL-3.0）、iText/Ghostscript（AGPL）、MySQL Connector/J（GPL 例外复杂）、Tiptap Pro（商业）、Sentry SDK（BSL）。

**替代**：Valkey、SeaweedFS、Quartz + ShedLock、PDFBox、MariaDB Connector/J、Tiptap 核心（MIT）、GlitchTip（MIT）。

拿不准时：先查 `docs/09-开源组件选型清单.md` 的许可证列；仍拿不准就停下来问，不要先加再说。

### 8.4 内容与文案门禁

- 不出现「订阅 / 付费墙 / 商业授权 / open-core 商业版 / 限时优惠」等商业化表述（第三方托管可选能力除外，且必须标注）。
- P1 不写「录音 / 麦克风 / ASR」作为主流程；提到时必须标 **P2**。
- AI 生成内容必须有出处或 `[待确认]`；不得出现“AI 补写的事实”。
- 专有名词按 `docs/01` 的术语口径与 `docs/09` 的组件命名；不新造英文缩写。
- 中文文案遵守 `docs/10-文案库与交互脚本.md` 的语气与禁用词。

---

## 9. 例外路径

### 9.1 紧急修复（hotfix）

1. 仍建 change：`hotfix-<id>`，只写 `proposal.md` + `tasks.md`（说明事故、影响、最小修复）。
2. 可以不等完整 specs 先修，但必须在 **48 小时内**补 `specs/` delta 并 `openspec validate --strict`。
3. 在 PR 描述里标注 `HOTFIX` 与补规格的截止时间。

### 9.2 纯文档/工具变更

- 仍走 change（proposal + tasks 即可；不需要行为 spec 时在 proposal 写“无行为变更”）。
- 归档时如确实没有 capability 变化，可用 `openspec archive --skip-specs`，但必须在汇报里说明理由。

### 9.3 OpenSpec / Superpowers 不可用

- 缺 OpenSpec 根 → 停下请用户初始化；**不手写 `openspec/`**。
- 缺技能 → 说明缺失，按本文件 §4 的手工等价清单执行，并把清单写进汇报；不得伪造“已按技能执行”。
- 网络/模型不可用 → 只做本地可验证的事；不要凭记忆编 API、版本号、价格。

---

## 10. 红线（看到就停）

1. 在 propose 阶段写产品代码 / 装依赖 / 脚手架。
2. 未批准就执行计划，或计划没写完就开工。
3. 直接改 `openspec/specs/**`。
4. 在 `main` 上开发，或一个分支塞两个 change。
5. 先写实现再补测试，或测试没跑就勾任务。
6. 用“应该/大概/看起来”汇报完成。
7. 擅自扩大范围（顺手重构、顺手加功能、顺手改文案）。
8. 引入红线依赖，或未查许可证就加包。
9. 写商业化功能/文案，或把 P2 的录音能力写进 P1 主流程。
10. 让 AI 编造人名、数字、事件、对话；无出处的事实不标 `[待确认]`。
11. 提交密钥、真实用户数据、`.env`、音频/照片样本。
12. 未经用户选择就合并、推送、打 tag、发布。

---

## 11. 初始化状态（已于 2026-11-25 执行）

```bash
# 已完成，不要重复执行：
#   git init -b main && git add -A && git commit -m "chore: initial design docs ..."
#   openspec init --tools dsh --language zh-CN --scope project --no-animation
#   openspec/config.yaml 的 context 已写入项目定位、P1 范围、技术栈、groupId、许可证边界

# 新克隆后的自检：
openspec list --json          # root 不为 null
python scripts/check_links.py # 0 坏链
cd server && ./mvnw -B verify # 199 个测试
cd app && pnpm test && pnpm build && pnpm e2e && pnpm tauri build
```

> `openspec init` 可能会向 `AGENTS.md` 追加受管区块；保留本文件的流程约定，让受管区块单独存在，不要重复粘贴 OpenSpec 的命令说明。

---

## 12. 交接模板（每个回合结束必须给）

```markdown
Change: <change-id>（阶段：propose / apply / verify / archive）
Done:
- <完成的任务编号与一句话>
Evidence:
- `<命令>` → <关键输出/通过数/坏链数>
- `openspec validate "<id>" --strict` → <结果>
Rulings:
- <决定> — <理由> — <错了的代价>
Open:
- <待用户拍板的问题，最多 3 条>
Next:
- <下一步唯一动作>
```

**汇报纪律**：先给结论与证据，再给细节；不贴整段日志；不重复用户已经知道的内容；不把“计划”说成“已完成”。
