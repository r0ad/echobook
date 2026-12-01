# 回声册 · EchoBook

> **把家人的声音，做成一本书。**
> 长辈只要对着手机讲，AI 把口述整理成能读的章节，家人补照片、校事实，最后印成一本**每一页都能扫码听见本人原声**的精装回忆录。

[![License: AGPL-3.0](https://img.shields.io/badge/license-AGPL--3.0-blue.svg)](LICENSE)
[![Clients: Apache-2.0](https://img.shields.io/badge/clients-Apache--2.0-green.svg)](app/LICENSE)
[![Docs: CC BY 4.0](https://img.shields.io/badge/docs-CC%20BY%204.0-lightgrey.svg)](docs/LICENSE)
[![Tauri 2](https://img.shields.io/badge/Tauri-2-24C8DB.svg)](https://v2.tauri.app/)
[![Vue 3](https://img.shields.io/badge/Vue-3-42B883.svg)](https://vuejs.org/)
[![Java 17](https://img.shields.io/badge/Java-17-orange.svg)](https://openjdk.org/projects/jdk/17/)
[![Status: P0 skeleton](https://img.shields.io/badge/status-P0%20skeleton-brightgreen.svg)](#项目状态)

> **项目状态：P0 平台骨架 + 桌面/Web 界面已落地（2026-11）。** `server/` 可构建、可启动，199 个测试通过（另有真实 LLM 冒烟默认排除：追问/成稿/记忆与全链各 1 条）；`app/` 是 Vue 3 + Element Plus 的界面，已接后端并跑通：建书 → 文字讲述/照片上传 → 会话追问（SSE）→ 记忆抽取/确认 → 引用优先成稿 → 12 主题目录 → PDF 预览下载；**界面已按统一设计系统重做**（暖纸墨色令牌、衬线标题、八页统一外壳、书架/讲述/会话/记忆/成稿/目录/预览，桌面与 390px 双端），`app` 15 个单测 + 20 条 Playwright（含 8 桌面 + 4 移动视觉基线）；邮箱密码注册/登录（JWT，BCrypt）已接入，未登录会跳登录页，演示账号 `demo@echobook.local / demo1234`；**Playwright 从界面走同一条全链（含登录/注册用例）**（Edge）；会话页会显示「AI 已接入 · 模型」或「AI 未配置 · 本地回复」，无 key 时不再静默降级；窄屏（390×844）有独立移动端用例与 Vant 底部导航。Android debug APK 已构建并通过 aapt2 校验（包名 `cn.echobook.app`、minSdk 24），并在 x86_64 模拟器实测书架加载（debug 允许明文 HTTP，release 不放开）；release AAB 已用临时证书签名并通过 `jarsigner` 校验（签名材料只读环境变量，正式签名走 CI secret）；iOS 配置可用 `scripts/check_ios_config.sh` 校验，构建需 macOS（未验证）；Tauri 桌面壳已通过 `cargo check`，Windows NSIS/MSI 安装包已构建（未签名，本地验证）；`scripts/smoke_desktop_exe.mjs` 判定桌面进程能否存活（DSH 沙箱内按 SKIP，需在普通终端/桌面人工验证）；打包后可在应用内「服务器」设置后端地址，测试连接确认可达后保存，后端按允许列表放行 Tauri 来源的 CORS；桌面启动会写 `%LOCALAPPDATA%\EchoBook\logs\startup.log`（失败回退 TEMP），打包桌面默认连 `http://127.0.0.1:18080`，连不上时顶部有提示；另有 `scripts/verify_clean_checkout.sh` 验证「干净检出可构建 Android」。
>
> **P1 范围（2026-11 调整）**：先以**文字 + 照片**跑完整条出书链路（讲述 → 会话/记忆 → 成稿 → 整理 → 排版预览）；需要语音时用系统输入法听写，**原生录音/ASR 放到 P2**。见 [docs/13](docs/13-记忆与对话系统.md)、[docs/14](docs/14-书籍整理方案.md)。

---

## 为什么开源

回忆录这件事，最怕的不是贵，是**十几年后打不开**。

- 书里的二维码指向谁的服务器？公司不在了怎么办？
- 录下的声音存在哪？能不能带走？
- AI 改写了我的话，改了什么？谁批准印刷的？

竞品的答案是「请相信我们」。我们的答案是：**把整套系统开源，让你可以自己跑一份。**

- **数据可导出**：原始音频、逐字稿、成稿、照片、PDF，一键打包，格式公开。
- **可自托管**：`docker compose up` 起一套完整服务，数据只在自己机器上。
- **AI 可替换**：ASR / LLM / TTS 全部走 Provider 接口，接 OpenAI 兼容端点、Ollama、vLLM、FunASR 都行，不绑定任何一家云。
- **成书可复现**：排版在服务端确定性渲染，同一份书稿永远出同一本 PDF。

开源不是营销手段，是**这个产品承诺的一部分**。

---

## 它是什么

| 角色 | 用什么 | 做什么 |
|---|---|---|
| 长辈（讲述者） | 短信/微信里的一个链接，**不装 App、不注册** | 点开就讲，AI 追问一两句，结束 |
| 子女（组织者） | Android / iOS / macOS / Windows App | 选题、听回放、对稿、排版、下单印书 |
| 家人（协作者） | 链接或 App | 投票选题、补照片、留言、确认事实 |
| 读者（第三代） | 扫书上的二维码 | 听原声、看文稿、留一句话 |

**一本书长这样**：8 个章节、30–60 篇故事、200 页左右、精装彩印；每篇标题下有一个二维码，扫开是讲述者当时的声音。

---

## 核心能力

- 📝 **零门槛讲述（P1 文字+照片）**：免安装 H5，两步开始写；可传 1–9 张照片；断网草稿本地保留，联网自动续传。语音用系统输入法听写，不装插件。
- 🧠 **会追问、也有记性**：基于刚讲的内容追问细节（"你刚才说院子里有棵槐树，夏天在树下做什么？"），最多 3 轮；人物/地点/事件/未解问题进「书籍记忆」，每条都能点回原话。**当前进度**：追问与会话已通，记忆的抽取/确认/查询已落地，记忆注入追问待下一片。
- ✍️ **引用优先的成稿**：每段文字都能点回讲述原文；人名/地名/年份/数字必须能在原文里找到，找不到就标黄让你确认——**AI 不许编**。**当前进度**：确定性成稿已落地；配置 API key 后可走真实模型（DeepSeek `deepseek-v4-flash`），逐字出处、`[待确认]` 与失败回退保持不变；事实校验规则待补。
- 🗂️ **从散稿到目录**：自动归类 12 主题、生成卷/章/篇草案、检测重复与缺口，拖拽可改、版本可回滚。
- 👨‍👩‍👧 **全家一起完成**：投票选题、照片墙、语音留言、事实确认，四个角色分权。
- 📖 **打印级排版**：服务端 Chromium + Paged.js 渲染，出血/DPI/字体/页码预检，跨页预览。
- 🔊 **每页可听（P2）**：稳定短链 + 原始音频独立存储 + 一键导出，服务停了声音还在；P1 先做「扫码看这页」。
- 🖥️ **四端原生**：一套 Vue 3 代码，Tauri 2 打包 Android / iOS / macOS / Windows；录音走原生插件（P2），P1 不赌 WebView 采集。

---

## 架构

```mermaid
flowchart LR
  subgraph C["客户端"]
    A1["Tauri 2 App<br/>Android·iOS·macOS·Windows"]
    A2["轻入口 H5<br/>免安装讲述"]
    A3["运营后台"]
  end
  subgraph S["服务端 Java 17 / Spring Boot 3.5"]
    B1["eb-app<br/>书·家庭·订单·授权"]
    B2["media-worker<br/>转码·波形·封面"]
    B3["ai-worker<br/>ASR·访谈·成稿·事实校验"]
    B4["print-worker<br/>排版·PDF·POD"]
  end
  subgraph AI["AI 层（可替换）"]
    D1["任意 OpenAI 兼容端点<br/>DeepSeek · 通义 · Ollama · vLLM"]
    D2["FunASR / 云端 ASR"]
  end
  subgraph D["数据"]
    E1["MySQL 8"]
    E2["Valkey / Redis"]
    E3["S3 兼容存储<br/>SeaweedFS / MinIO / 阿里 OSS"]
    E4["Chroma 向量库"]
  end
  A1 --> B1
  A2 --> B1
  A3 --> B1
  B1 --> E1 & E2 & E3
  B1 --> B2 & B3 & B4
  B3 --> D1 & D2
  B3 --> E4
  B4 --> E3
```

详细设计：[技术架构与选型](docs/03-技术架构与选型.md)

---

## 快速开始（服务端 + 桌面/Web + Android debug 已可跑；iOS 需 macOS）

```bash
# 1. 服务端本地开发（dev-lite：H2 + 本地文件存储，无需 Docker / 密钥）
cd server
./mvnw -B verify                                    # 199 个测试
./mvnw spring-boot:run -Dspring-boot.run.profiles=dev-lite
curl http://localhost:8080/api/v1/meta
curl -H 'X-Demo-User: demo@echobook.local' http://localhost:8080/api/v1/books

# 2. 容器方式（M1 起完整可用；当前镜像需本地构建）
cp .env.example .env
docker compose --env-file .env -f deploy/docker-compose.yml --profile local-ai up -d --build

# 3. 前端（monorepo 规划在 app/，尚未开始）
# 界面（另开终端；后端固定 18080，见下方端口说明）
cd app && pnpm install
pnpm dev              # http://127.0.0.1:5173
# 先启动后端（当前终端或另一个终端）
cd server && java -jar eb-bootstrap/target/eb-bootstrap-0.1.0-SNAPSHOT.jar \
  --spring.profiles.active=dev-lite --server.port=18080
```

P0 的鉴权是占位：请求头 `X-Demo-User` 指定邮箱，缺省 `demo@echobook.local`（dev-lite 种子用户）。无 GPU / 无 API Key 也能开发。

自托管完整指南：[docs/12-自托管部署设计](docs/12-自托管部署设计.md)。

---

## 仓库结构（规划）

```
.
├─ app/                 # 客户端 monorepo（Apache-2.0）
│  ├─ apps/{shell,mobile,desktop,web,admin}
│  ├─ packages/{core,ui,platform,book-renderer}
│  └─ src-tauri/plugins/recorder    # 自研录音插件（P2；P1 用系统输入法）
├─ server/              # Java 后端（AGPL-3.0）；groupId io.r0ad.echobook
│  ├─ eb-domain / eb-application / eb-infrastructure / eb-presentation
│  └─ eb-{media,ai,print}-worker
├─ deploy/              # docker compose / k8s / 备份脚本
├─ docs/                # 产品与技术设计（CC BY 4.0）
├─ LICENSES/            # 许可证全文
├─ CONTRIBUTING.md
├─ GOVERNANCE.md
├─ ROADMAP.md
├─ SECURITY.md
└─ CODE_OF_CONDUCT.md
```

---

## 部署形态：Docker 优先，云 API 兜底

开源项目不是「必须买云服务」才跑得起来。每一类能力都先给 Docker 方案；Docker 不好走的（短信、推送、支付、POD 印刷、部分语音服务）再走云 API。同类能力尽量收敛到**同一种协议**，改配置就能换供应商。

| 能力 | Docker 自托管 | 云 API（示例） | 统一协议 |
|---|---|---|---|
| 大模型 | Ollama / vLLM | DeepSeek、硅基流动、阿里云百炼、火山方舟 | OpenAI `chat/completions` |
| 语音识别 | FunASR | 硅基流动、阿里云、火山引擎 | OpenAI `audio/transcriptions` + 适配器 |
| 向量 | Ollama / TEI | 硅基流动、百炼 | OpenAI `embeddings` + 适配器 |
| 语音合成 | CosyVoice2 | 硅基流动、阿里云、火山引擎 | OpenAI `audio/speech` + 适配器 |
| 对象存储 | SeaweedFS | 阿里云 OSS、S3、R2 | S3 |
| 短信 / 推送 | 邮件 + Web Push | 阿里云/腾讯云 SMS、FCM/APNs | 适配器 |
| 印刷 | 导出 PDF 自行打印 | POD 服务商 API | 适配器（可选） |

三种部署组合：`local`（全 Docker，零 API Key）、`cloud`（AI 走 API，其余 Docker）、`hybrid`（ASR 本地、LLM 云端）。每类能力的 protocol / baseUrl / model / key 配置模板见 [`deploy/env.providers.example`](deploy/env.providers.example)；详见 [docs/03](docs/03-技术架构与选型.md) 与 [docs/12](docs/12-自托管部署设计.md)。

---

## 文档

| 文档 | 内容 |
|---|---|
| [00 · 总览](README.md) | 你正在看的这一页 |
| [01 · 市场与竞品调研](docs/01-市场与竞品调研.md) | Remento / Storyworth / 国内 6 家 / 价格带 / 失败模式 |
| [02 · 产品设计文案（PRD）](docs/02-产品设计文案-PRD.md) | 定位、角色、旅程、页面清单、部署形态与成本、指标 |
| [03 · 技术架构与选型](docs/03-技术架构与选型.md) | 四端、Tauri 2、Vue 3、Java、媒体/AI/印刷管道 |
| [04 · 数据模型与接口契约](docs/04-数据模型与接口契约.md) | ER、DDL、REST/SSE、状态机、错误码 |
| [05 · AI 能力设计](docs/05-AI能力设计.md) | 会话/记忆抽取、成稿、事实校验、书籍整理、ASR（P2） |
| [06 · 成书与印刷生产](docs/06-成书与印刷生产.md) | 开本版式、排版管线、PDF 预检、二维码、POD、质检 |
| [07 · 合规与安全](docs/07-合规与安全.md) | 个保法、声音权、AI 标识、印刷性质、威胁模型、上线清单 |
| [08 · 研发计划与里程碑](docs/08-研发计划与里程碑.md) | 团队、12 周 MVP、Spike、风险、预算、质量门禁 |
| [09 · 开源组件选型清单](docs/09-开源组件选型清单.md) | 组件、版本、许可证、禁用清单、自研理由 |
| [10 · 文案库与交互脚本](docs/10-文案库与交互脚本.md) | 语气、页面文案、短信/推送、敏感场景、适老化 |
| [11 · 开源项目设计](docs/11-开源项目设计.md) | 许可证策略、不做 open-core、治理、插件 SPI、发布 |
| [12 · 自托管部署设计](docs/12-自托管部署设计.md) | 三种拓扑、compose、反代、备份、升级、排障 |
| [13 · 记忆与对话系统](docs/13-记忆与对话系统.md) | 会话模型、L0–L4 记忆分层、写读管线、上下文包、方案对比 |
| [14 · 书籍整理方案](docs/14-书籍整理方案.md) | 素材卡、主题归类、编排算法、缺口检测、编排台、页数估算 |
| [15 · 参考实现笔记](docs/15-参考实现笔记-llm-gateway.md) | 从 llm-gateway 搬来的分层、限流、SSE、RAG、熔断参数与踩坑 |

---

## 路线图

见 [ROADMAP.md](ROADMAP.md)。摘要：

- **M0 设计公开**（当前）：调研、PRD、架构、契约、记忆/整理、开源治理、合规口径
- **M1 Alpha**（第 3 月）：文字+照片讲述 → 会话/记忆 → 成稿 → 自动整理 → PDF 预览；dev-lite 可跑（语音输入走系统输入法）
- **M2 Beta**（第 5 月）：Tauri 四端、原生录音/ASR（可选）、二维码播放、协作、compose 自托管
- **M3 1.0**（第 7 月）：印刷集成（可选）、托管服务组件（可选）、后台、安全审计
- **M4 生态**（第 12 月）：插件、视频、小程序、多人合著、社区适配器

---

## 参与

- 先读 [CONTRIBUTING.md](CONTRIBUTING.md)，从 `good first issue` 开始。
- 设计讨论走 GitHub Discussions；重大变更走 RFC（见 [GOVERNANCE.md](GOVERNANCE.md)）。
- 安全漏洞请按 [SECURITY.md](SECURITY.md) 私下报告，不要开公开 issue。
- 我们遵守 [Contributor Covenant](CODE_OF_CONDUCT.md)。

---

## 许可证

本项目采用**分目录许可**：

| 目录 | 许可证 | 为什么 |
|---|---|---|
| `server/` 及根目录构建脚本 | **AGPL-3.0-or-later** | 服务端是产品核心；AGPL 的网络条款保证「改了并对外提供服务」的衍生版本仍然开源 |
| `app/`（Tauri 客户端） | **Apache-2.0** | 客户端要能进 App Store、要被其他项目自由复用，专利授权明确 |
| `docs/` | **CC BY 4.0** | 文档允许转载与改编，署名即可 |

本项目**不提供商业授权、闭源集成或 OEM 版本**；第三方托管须遵守 AGPL 与商标规则。详见 [docs/11-开源项目设计](docs/11-开源项目设计.md)。

> "EchoBook / 回声册" 名称与 Logo 为项目商标，不在代码许可证授权范围内。详见 [TRADEMARK.md](TRADEMARK.md)。

---

## 致谢

- 产品形态受 [Remento](https://www.remento.co/)、[Storyworth](https://welcome.storyworth.com/) 启发；本项目与二者无关联。
- 站在这些开源项目肩上：Tauri、Vue、Spring Boot、FunASR、Playwright、Paged.js、PDFBox、SeaweedFS、Chroma、Sa-Token、MyBatis-Plus。
- AI 层的部分设计思路参考了 **llm-gateway**（见 [参考实现笔记](docs/15-参考实现笔记-llm-gateway.md) 与 [开源项目设计 §13](docs/11-开源项目设计.md)）；**仅参考源码与实现，不作为依赖**，本项目可只配一个 OpenAI 兼容端点独立运行。
