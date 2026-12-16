# 回声册 · EchoBook

> **让家人讲，AI 整理，你校对，最后印成一本能翻开的书。**
> 每一段文字都能点回讲述原话——AI 只整理，不编造。

[![CI](https://github.com/r0ad/echobook/actions/workflows/ci.yml/badge.svg)](https://github.com/r0ad/echobook/actions/workflows/ci.yml)
[![Release](https://img.shields.io/badge/release-v0.1.0-orange.svg)](CHANGELOG.md)
[![License: AGPL-3.0](https://img.shields.io/badge/license-AGPL--3.0-blue.svg)](LICENSE)
[![Tauri 2](https://img.shields.io/badge/Tauri-2-24C8DB.svg)](https://v2.tauri.app/)
[![Vue 3](https://img.shields.io/badge/Vue-3-42B883.svg)](https://vuejs.org/)
[![Java 17](https://img.shields.io/badge/Java-17-orange.svg)](https://openjdk.org/projects/jdk/17/)

![书架](docs/assets/screenshot-books.png)

## 它解决什么

家里老人有讲不完的故事，但没人有时间把它们写下来；市面上的回忆录服务又要求老人「像写作业一样」每周交一篇。

回声册换了个顺序：**先让老人讲，剩下的交给系统**。

- 🎙️ 讲一段，AI 追问细节，整理成能读的文章
- 🔍 每段都能点回原话；找不到出处就标 `[待确认]`
- 🗂️ 自动归入 12 个主题，生成章节与缺口清单
- 📖 服务端排版，导出带封面/目录的 PDF
- 🏠 整套系统可自托管，数据留在自己机器
- 🖥️ 一套 Vue 3 代码，打包 Windows / macOS / Android / iOS

## 三分钟跑起来

```bash
git clone https://github.com/r0ad/echobook.git && cd echobook/server
./mvnw spring-boot:run -Dspring-boot.run.profiles=dev-lite \
  -Dspring-boot.run.arguments="--server.port=18080"
```

另开一个终端：

```bash
cd echobook/app && pnpm install && pnpm dev
```

打开 http://127.0.0.1:5173，用 `demo@echobook.local` / `demo1234` 登录。

> 零密钥、零 GPU、零 Docker 也能跑；语音用系统输入法听写。

Docker 自托管最小闭环：`cp .env.example .env`、填写数据库密码与 JWT 密钥后，运行 `docker compose --env-file .env -f deploy/docker-compose.yml up -d --build`。默认只构建并启动 MySQL、后端与 Nginx（托管前端静态文件并反代 API），照片保存在 `uploads` 卷；尚未接入的缓存、对象存储、媒体/AI/印刷 worker 不随默认栈启动。详见 [自托管说明](deploy/README.md)。

## 现在到哪了

**v0.1.0 公开预览**：主链路已经能跑通，但不是完成品。

- ✅ 服务端注册登录、账号注销与 30 天冷静期恢复（到期级联清理账号相关数据与照片）、书/讲述/照片（成员专属列表、带鉴权取图与刷新恢复）、SSE 追问、记忆、引用优先成稿、人工修订与待确认、成稿事实逐条核对（确认/更正/删段，未核对不得确认入书或预览）、按讲述确认最终稿（成稿/原话）、12 主题目录、按最终稿生成 PDF 预览
- ✅ 桌面/Web 八页界面 + 390px 移动端；成稿三标签、修订编辑、逐条事实核对与预览来源汇总；真实 LLM 接入（DeepSeek `deepseek-v4-flash` 实测，失败自动回退）
- ✅ Windows 安装包（未签名）、Android debug APK（模拟器实测）；Android release 仅自签，iOS 需 macOS
- 🚧 家庭协作、档案导出、二维码扫码播放、一键自托管验收、运营后台
- ⏸ P2：原生录音、正式签名/上架

完整状态与未做项见 [ROADMAP.md](ROADMAP.md)。

## 为什么开源

回忆录最怕的不是贵，是十几年后打不开：二维码指向谁的服务器？声音能不能带走？AI 改了什么？

所以我们把整套系统开源：**你可以自己跑一份，数据在自己手里。** 详见 [为什么开源](docs/11-开源项目设计.md)。

## 文档

- [产品设计（PRD）](docs/02-产品设计文案-PRD.md) · [技术架构](docs/03-技术架构与选型.md) · [数据与 API](docs/04-数据模型与接口契约.md)
- [AI 能力](docs/05-AI能力设计.md) · [成书与印刷](docs/06-成书与印刷生产.md) · [合规与安全](docs/07-合规与安全.md)
- [自托管部署](docs/12-自托管部署设计.md) · [记忆与对话](docs/13-记忆与对话系统.md) · [书籍整理](docs/14-书籍整理方案.md)
- 全部文档与发布清单见 [docs/](docs/) 与 [docs/16](docs/16-发布与仓库设置.md)

## 参与

- 从 [`good first issue`](https://github.com/r0ad/echobook/labels/good%20first%20issue) 开始；先读 [CONTRIBUTING.md](CONTRIBUTING.md)
- 想法走 [Discussions](https://github.com/r0ad/echobook/discussions)，重大变更走 RFC（[GOVERNANCE.md](GOVERNANCE.md)）
- 安全漏洞请按 [SECURITY.md](SECURITY.md) 私下报告

## 许可证

`server/` AGPL-3.0 · `app/` Apache-2.0 · `docs/` CC BY 4.0。名称与 Logo 保留，fork 请改名（[TRADEMARK.md](TRADEMARK.md)）。

不做数字复活，不克隆逝者声音，不公开发布用户的书。与 Remento、Storyworth 无关联。
