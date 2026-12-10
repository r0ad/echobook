# Changelog

本项目遵循 [Keep a Changelog](https://keepachangelog.com/zh-CN/1.1.0/) 与 [Semantic Versioning](https://semver.org/lang/zh-CN/)。

## [Unreleased]

### Changed

- 依赖升级：服务端 Spring Boot 4.2 / Jackson 3 / JUnit 6 / Flyway 12；前端 Vite 8 / Vitest 5 / Pinia 4 / Vue Router 5 / TypeScript 6；Tauri 2.13；CI Actions 与 Docker 镜像更新到当前稳定版。对外行为与 API 契约不变。

## [0.1.0] - 2026-12-03

首个公开预览。可以跑通「建书 → 讲述/照片 → 会话追问 → 记忆 → 引用优先成稿 → 12 主题目录 → PDF 预览」，但不是完成品。

### Added

- 服务端：Java 17 / Spring Boot 3.5 多模块，书/讲述/照片、成员隔离、统一错误码与 Request-Id。
- 账号：邮箱+密码注册登录、BCrypt、JWT、用户隔离、演示账号。
- 会话：多轮追问、暂停/继续、SSE 回放、真实 LLM 与确定性回退。
- 记忆：人物/地点/事件/未解问题抽取、逐字出处、确认/忽略、书级列表。
- 成稿：引用优先、逐段出处、`[待确认]`、版本化、真实模型与回退。
- 目录：12 主题归类、章节草案、缺口清单、版本化。
- 预览：封面/目录/章节 PDF、中文字体守卫、页数统计。
- 客户端：Vue 3 + Element Plus 八页界面、统一设计令牌、390px 移动端、视觉基线。
- 桌面：Tauri 2 壳、Windows NSIS/MSI 构建、启动日志与 WebView2 数据目录处理。
- 移动：Android debug APK、release AAB 签名校验脚本；iOS 配置校验脚本（构建需 macOS）。
- 部署：Docker Compose、Nginx、Provider 配置模板、干净检出构建脚本。
- 文档：产品/架构/数据/AI/印刷/合规/部署/记忆/整理/发布共 16 篇。

### Known limitations

- Windows 安装包未签名，SmartScreen 会提示未知发布者。
- Android release 仅用临时证书验证，未上架；iOS 未在 macOS 上构建。
- 原生录音/ASR 为 P2；P1 使用系统输入法。
- 家庭协作、档案导出、二维码扫码播放、印刷 POD、运营后台尚未实现。
- 视觉基线仅在 Windows/Edge 生成，跨系统可能有像素差异。
