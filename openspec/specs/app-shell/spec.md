# app-shell Specification

## Purpose

TBD - created by archiving change add-app-shell. Update Purpose after archive.

## Requirements

### Requirement: 书架能读取并创建书

Web/桌面界面 SHALL 通过 `GET /api/v1/books` 展示当前用户的全部书，并允许通过 `POST /api/v1/books` 创建新书；创建成功后书架立即出现新书。

#### Scenario: 空书架创建第一本书

- **WHEN** 用户打开界面且后端返回空列表
- **THEN** 页面显示空状态与「写第一本」入口
- **AND** 提交书名后调用建书接口，成功后跳转到该书详情并出现在书架

#### Scenario: 后端不可用

- **WHEN** 列表请求失败或超时
- **THEN** 页面显示可读错误（含错误码与 requestId），并提供重试按钮，不显示空白页

### Requirement: 讲述页能写文字并上传照片

讲述页 SHALL 调用 `POST /api/v1/books/{bookId}/stories` 保存文字讲述，调用 `POST /api/v1/books/{bookId}/assets` 上传 JPEG/PNG 照片，并通过带身份认证的图片请求展示已保存的篇目与该书的已上传照片缩略图；刷新或重新进入该页后 SHALL 仍展示这些照片。上传后仅当缩略图实际加载成功时，页面 SHALL 提示「照片已上传」；图片加载失败时 SHALL 显示可读错误，不得以破图冒充上传展示成功。

#### Scenario: 写一段并看到它

- **WHEN** 用户输入不少于 20 字的讲述并提交
- **THEN** 页面显示「已保存」与该段文字，篇目计数加一
- **AND** 刷新后该段仍存在（来自服务端列表）

#### Scenario: 上传一张照片

- **WHEN** 用户选择一张 PNG 并上传
- **THEN** 页面显示已成功解码的缩略图与文件名，并提示「照片已上传」
- **AND** 超过 10MB 或类型不符时显示 413/415 对应文案

#### Scenario: 刷新后照片仍在

- **WHEN** 用户上传照片后刷新或重新进入该书的讲述页
- **THEN** 页面从服务端读取该书照片并展示已成功解码的缩略图
- **AND** 不展示其他书的照片

#### Scenario: 图片加载失败不显示成功提示

- **WHEN** 上传请求成功但页面加载缩略图失败
- **THEN** 页面显示图片加载失败的可读错误
- **AND** 页面不显示「照片已上传」成功提示

### Requirement: 会话页能追问并显示流式回复

会话页 SHALL 创建/打开会话、发送消息，并通过 SSE 显示 `message.delta` 拼接的回复；刷新后消息仍可见。

#### Scenario: 发一条并收到回复

- **WHEN** 用户在会话输入框发送消息
- **THEN** 页面先显示用户消息，再逐段显示助手回复
- **AND** 回复完成后消息持久化，刷新页面仍能看到两条消息

#### Scenario: 达到追问上限

- **WHEN** 助手已回复 3 次后用户继续发送
- **THEN** 页面显示收尾文案且会话状态变为已结束，不再调用模型

### Requirement: 记忆可确认与忽略

记忆页 SHALL 列出候选记忆并支持确认/忽略；确认后的记忆显示为「已确认」，忽略后默认不再出现在待确认列表。

#### Scenario: 确认一条地点记忆

- **WHEN** 用户点击某条候选的「确认」
- **THEN** 该条状态变为 confirmed 且列表按筛选重新加载
- **AND** 刷新后状态保持

### Requirement: 成稿可生成、展示出处并切换版本

成稿页 SHALL 生成引用优先成稿，逐段显示正文与原文出处，并允许在版本间切换。

#### Scenario: 生成并查看旧版

- **WHEN** 用户对同一篇讲述连续生成两次
- **THEN** 页面显示 v2，并可切换到 v1
- **AND** 每段都展示可核对的原文出处

### Requirement: 目录与 PDF 预览可打开

目录页 SHALL 生成并展示 12 主题章节与缺口；预览页 SHALL 请求 PDF、显示页数，并支持下载或新窗口打开。

#### Scenario: 生成目录并预览成书

- **WHEN** 用户点击「生成目录」再点击「生成预览」
- **THEN** 页面显示章节列表、缺口数，以及「共 N 页」的 PDF 下载入口
- **AND** 下载内容以 `%PDF-` 开头

### Requirement: 桌面壳加载同一界面

Tauri 2 桌面壳 SHALL 加载与 Web 相同的构建产物，并可通过项目脚本在 Windows 上开发运行；不要求本 change 完成签名与商店分发。

#### Scenario: 桌面开发模式启动

- **WHEN** 开发者执行桌面开发命令
- **THEN** 出现应用窗口并加载书架页面，接口请求指向可配置的后端地址

### Requirement: Android debug APK 可构建

系统 SHALL 能通过仓库内脚本构建出 Android debug APK，并且构建产物是可检查的（不是只在文档里声明支持）。

#### Scenario: 本机构建成功

- **WHEN** 开发者在本机执行 Android debug 构建
- **THEN** 生成 APK 文件，退出码为 0
- **AND** APK 的包名为 `cn.echobook.app`、版本号来自 `app/package.json`

#### Scenario: 构建产物可被脚本判定

- **WHEN** 执行 `scripts/check_android_apk.sh`
- **THEN** 脚本用 `aapt2 dump badging` 读取 APK，断言包名、版本号与 minSdk 符合预期
- **AND** 脚本失败时以非 0 退出并打印缺失项

### Requirement: 移动端 API 基址可在构建时注入

系统 SHALL 允许在构建移动端时指定后端地址，且默认不把 `127.0.0.1` 硬编码进 APK。

#### Scenario: 模拟器指向宿主机

- **WHEN** 以 `VITE_API_BASE_URL=http://10.0.2.2:18080` 构建 Android 包
- **THEN** 应用内所有 API 请求走该地址

#### Scenario: 真机指向局域网

- **WHEN** 以 `VITE_API_BASE_URL=http://192.168.x.x:18080` 构建并安装到同一局域网真机
- **THEN** 应用能读到后端返回的书架数据（后端需监听非回环地址）

### Requirement: 调试构建允许明文 HTTP，正式构建不允许

系统 SHALL 只在 debug 构建中放开 cleartext HTTP，release 构建保持 Android 默认的 HTTPS 限制。

#### Scenario: debug 可连本地后端

- **WHEN** 安装 debug APK 并访问 `http://10.0.2.2:18080`
- **THEN** 请求成功，不被 `NetworkSecurityPolicy` 拦截

#### Scenario: release 不放开明文

- **WHEN** 检查 release 的合并清单/网络安全配置
- **THEN** 不包含全局 `usesCleartextTraffic=true`

### Requirement: iOS 工程配置与构建边界明确

系统 SHALL 提供 iOS 侧配置与可执行的构建步骤说明；在无法构建的平台上不得宣称构建通过。

#### Scenario: Windows 上如实说明

- **WHEN** 开发者在 Windows 上查看 `app/README.md` 的 iOS 部分
- **THEN** 明确写出需要 macOS + Xcode，并给出 `pnpm tauri ios init` / `pnpm tauri ios build` 的步骤
- **AND** 仓库状态与汇报中不出现「iOS 构建通过」

### Requirement: 干净检出后可直接构建 Android

系统 SHALL 在未执行过 `tauri android init` 的干净检出上直接完成 Android debug 构建。

#### Scenario: 新克隆直接构建

- **WHEN** 新克隆仓库并安装依赖后执行 Android debug 构建
- **THEN** 构建成功产出 APK，不需要先运行 `pnpm tauri android init`
- **AND** `scripts/check_android_apk.sh` 对产物断言通过

### Requirement: Windows 桌面安装包可构建

系统 SHALL 在 Windows 上通过 `pnpm tauri build` 产出可安装的桌面产物，且不依赖开发服务器。

#### Scenario: 构建 NSIS 与 MSI

- **WHEN** 在仓库的 `app/` 下执行 `pnpm tauri build`
- **THEN** `src-tauri/target/release/bundle/` 下出现 NSIS `.exe` 与 `.msi` 安装包
- **AND** 两个产物的版本与 `app/package.json` 的 `version` 一致

#### Scenario: 打包后前端来自 dist

- **WHEN** 安装并启动打包产物
- **THEN** 应用加载内置前端资源，不请求 `localhost:5173` 开发服务器

### Requirement: 安装包元数据可核对

系统 SHALL 在安装包与可执行文件中写入统一的名称、标识与发布者。

#### Scenario: 产物元数据

- **WHEN** 检查安装包文件名或可执行文件版本信息
- **THEN** 产品名为 `EchoBook`、标识为 `cn.echobook.app`、版本为 `0.1.0`
- **AND** 发布者为 `EchoBook`

### Requirement: 窄屏显示底部导航

系统 SHALL 在视口宽度 ≤768px 时显示底部五个入口（书架、讲述、会话、记忆、目录），并高亮当前路由；在更宽视口下 SHALL 只显示顶部导航。

#### Scenario: 进入一本书的讲述页

- **WHEN** 视口宽 390px 的用户打开 `/books/<id>`
- **THEN** 底部出现五个入口，且「讲述」为选中态
- **AND** 顶部横向导航不可见

#### Scenario: 桌面视口不显示底部导航

- **WHEN** 视口宽 1280px 的用户打开同一页面
- **THEN** 顶部导航可见，底部导航不渲染或不可见

### Requirement: 窄屏可完成建书与讲述

系统 SHALL 允许用户在 390px 宽、触屏设备上完成「新建书 → 写一段讲述 → 生成目录」，主要按钮可点击且不被底部导航遮挡。

#### Scenario: 手机尺寸完成最小闭环

- **WHEN** 用户在 390×844 视口新建一本书并写一段不少于 20 字的讲述
- **THEN** 讲述保存成功
- **AND** 进入目录页可以生成目录并看到至少一个章节

### Requirement: release 产物按环境变量签名

系统 SHALL 在四个签名相关环境变量齐全且 keystore 文件存在时，为 Android release 产物签名；缺少任一变量时 SHALL 仍可构建，但产物未签名，并在构建日志中给出明确提示。

#### Scenario: 提供签名材料

- **WHEN** 构建者设置 keystore 路径、别名、store 密码、key 密码后执行 release 构建
- **THEN** 产出的 AAB 通过 `jarsigner -verify` 校验
- **AND** 仓库中不出现 keystore 或密码

#### Scenario: 未提供签名材料

- **WHEN** 构建者未设置签名变量就执行 release 构建
- **THEN** 构建完成但产物未签名
- **AND** 日志明确说明「未签名，不能上架」

### Requirement: 产物校验脚本

系统 SHALL 提供脚本定位 release AAB、断言文件存在且大小合理；带 `--require-signed` 时 SHALL 断言签名有效，签名缺失时以非零退出。

#### Scenario: 校验已签名产物

- **WHEN** 构建者对已签名 AAB 运行 `scripts/check_android_release.sh --require-signed`
- **THEN** 脚本输出 OK 并以 0 退出

#### Scenario: 产物未签名

- **WHEN** 构建者对未签名 AAB 运行同一脚本的 `--require-signed`
- **THEN** 脚本以非零退出并说明未签名

### Requirement: iOS 构建配置可被确定性校验

仓库 SHALL 提供一个脚本，校验 iOS 构建所需的最小配置：应用标识符、产品名、版本号与 `app/package.json` 一致，`bundle.iOS.minimumSystemVersion` 存在且不低于 12，桌面图标文件存在。校验失败时 SHALL 以非 0 退出并指出缺失或冲突的字段。

#### Scenario: 配置正确

- **WHEN** 在仓库根执行 `bash scripts/check_ios_config.sh`
- **THEN** 输出 `OK: ios config` 并以 0 退出

#### Scenario: 缺少 iOS 配置

- **WHEN** 用 `--root` 指向一份删除了 `bundle.iOS` 的临时副本执行脚本
- **THEN** 以非 0 退出，输出指出 `bundle.iOS.minimumSystemVersion` 缺失

### Requirement: iOS 文档如实说明平台边界

`app/README.md` SHALL 写清 iOS 只能在 macOS + Xcode 上构建、`developmentTeam` 如何填写、模拟器与真机的后端地址差异；MUST NOT 宣称在 Windows 上已完成 iOS 构建或签名。

#### Scenario: 读者按文档操作

- **WHEN** 读者在 Windows 上查看 iOS 章节
- **THEN** 文档明确写着需要 macOS，并给出 `pnpm tauri ios init` / `pnpm tauri ios build` 的步骤
- **AND** 文档标注「本机未验证 iOS 构建」

### Requirement: 桌面应用可在运行期设置后端地址

系统 SHALL 允许用户在桌面应用中查看、修改和清除后端地址；保存后，后续所有 API 请求使用新地址，无需重启或刷新。

#### Scenario: 设置地址后请求命中新服务

- **WHEN** 用户在「服务器」中填入 `http://127.0.0.1:18080` 并保存
- **THEN** 书架请求发往 `http://127.0.0.1:18080/api/v1/books`
- **AND** 地址写入 `localStorage`，重启应用后仍生效

#### Scenario: 清除地址回到开发代理

- **WHEN** 用户清除已保存的地址
- **THEN** 请求回到相对路径 `/api/v1/...`（开发模式由 Vite 代理转发）
- **AND** `localStorage` 中对应键被删除

#### Scenario: 非法地址不保存

- **WHEN** 用户填入 `not-a-url` 或 `ftp://x` 并保存
- **THEN** 界面提示「地址需要以 http:// 或 https:// 开头」
- **AND** `localStorage` 保持原值不变

### Requirement: 服务器对话框可测试连接

系统 SHALL 在「服务器」对话框中提供「测试连接」动作；它用当前输入的地址请求后端 `GET /api/v1/meta`，不保存地址。

#### Scenario: 地址可达

- **WHEN** 用户填入 `http://127.0.0.1:18080` 并点击「测试连接」
- **THEN** 对话框显示「连接成功」与该后端的应用名/版本
- **AND** 地址尚未保存，清除对话框后仍使用原地址

#### Scenario: 地址不可达

- **WHEN** 用户填入一个没有服务监听的地址并点击「测试连接」
- **THEN** 对话框显示「连接失败」与可读原因（超时/网络错误/HTTP 状态）
- **AND** 界面不进入加载死循环，其他按钮仍可用

### Requirement: 保存绝对地址后跨域请求可用

系统 SHALL 在保存绝对后端地址后，让所有 API 请求指向该地址；后端按 CORS 白名单放行时，书架与建书行为与同源模式一致。

#### Scenario: 跨域建书

- **WHEN** 用户在桌面浏览器打开应用，保存 `http://127.0.0.1:18080`，然后创建一本书
- **THEN** 建书请求发往该绝对地址并成功，书架显示新书
- **AND** 刷新页面后地址仍保存在本地，书架仍能加载

#### Scenario: 非法地址

- **WHEN** 用户输入 `ftp://example.com` 并保存
- **THEN** 界面提示「地址需要以 http:// 或 https:// 开头」
- **AND** 本地已保存的地址不被覆盖

### Requirement: 干净检出可复现 Android 构建

系统 SHALL 提供 `scripts/verify_clean_checkout.sh`，把当前提交（`git worktree add --detach HEAD`）检出到临时目录，在隔离环境安装依赖并构建 Android debug APK，再用 `scripts/check_android_apk.sh` 验收。

#### Scenario: 干净检出构建成功

- **WHEN** 在本机已配置 Android SDK/NDK 与 Rust android target 的前提下运行 `bash scripts/verify_clean_checkout.sh`
- **THEN** 脚本在临时目录导出 HEAD、构建出 `app-universal-debug.apk`，并输出 `OK: clean checkout android build`
- **AND** 临时目录默认删除；`--keep` 时保留并打印路径

#### Scenario: 缺少构建环境

- **WHEN** 环境缺少 `ANDROID_HOME`/`NDK_HOME` 或 Rust android target
- **THEN** 脚本以非 0 退出，并明确指出缺哪一项，不输出成功的 OK 行

### Requirement: 打印计划不执行构建

脚本 SHALL 支持 `--print-plan`，只打印导出目录、构建命令与验收命令，不安装依赖、不构建。

#### Scenario: 文档与测试引用计划

- **WHEN** 运行 `bash scripts/verify_clean_checkout.sh --print-plan`
- **THEN** 输出包含 `git archive`、`pnpm install`、`tauri android build`、`check_android_apk.sh` 四个关键步骤
- **AND** 退出码为 0，且不联网

### Requirement: 桌面可执行文件可启动并保持存活

系统 SHALL 提供 `scripts/smoke_desktop_exe.mjs`，启动已构建的 Tauri 可执行文件，等待至少 5 秒并断言进程未退出。

#### Scenario: 构建产物可启动

- **WHEN** 存在构建产物并运行 `node scripts/smoke_desktop_exe.mjs`
- **THEN** 脚本启动该进程，等待 6 秒后确认仍在运行，输出 `OK: desktop process alive`，随后关闭进程
- **AND** 退出码为 0

#### Scenario: 进程启动即崩溃

- **WHEN** 启动的进程在等待期内以非 0 退出
- **THEN** 脚本输出 `FAIL:` 与退出码/信号，非 0 退出

#### Scenario: 没有构建产物

- **WHEN** 找不到可执行文件且未通过 `--exe` 指定
- **THEN** 脚本输出 `SKIP: desktop executable not found` 并以 2 退出，不算通过

#### Scenario: 在无法创建 WebView2 数据目录的沙箱中运行

- **WHEN** 进程以 101 退出且环境变量 `DSH_SESSION_ID` 存在
- **THEN** 脚本输出 `SKIP: running inside DSH sandbox`，提示到普通终端或双击验证，并以 2 退出
- **AND** 其他退出码仍按崩溃处理，不降级为 SKIP

### Requirement: debug 构建允许访问明文 HTTP 后端

Android debug 变体 SHALL 允许 cleartext HTTP，以便模拟器/真机连接本地开发后端。

#### Scenario: 模拟器连接 10.0.2.2

- **WHEN** debug APK 在模拟器中启动，后端地址为 `http://10.0.2.2:18080`
- **THEN** 书架加载 `GET /api/v1/books` 成功，不出现 `Failed to fetch`
- **AND** 页面能显示 dev-lite 种子书《我的一生》

#### Scenario: release 不放开明文

- **WHEN** 构建 release 变体
- **THEN** 不包含 debug 源集的 cleartext 声明，仍按 Android 默认（禁止明文）

### Requirement: 桌面启动过程必须留下可读日志

应用 SHALL 在 Windows 上无论是否有控制台，都把启动信息写入 `%LOCALAPPDATA%\EchoBook\logs\startup.log`。

#### Scenario: 正常启动

- **WHEN** 用户双击启动应用
- **THEN** 日志追加一行包含时间、版本、WebView2 数据目录与 `setup ok`
- **AND** 应用窗口正常出现

#### Scenario: 启动即失败

- **WHEN** Tauri 初始化失败（权限、WebView2、资源缺失等）
- **THEN** 同一个日志文件记录 panic 信息与错误文本
- **AND** 用户可在文档指引下找到该文件并提供给维护者

### Requirement: WebView2 数据目录必须可写且有兜底

应用 SHALL 在创建窗口前确定 WebView2 用户数据目录，并保证目录可创建。

#### Scenario: 默认目录

- **WHEN** 应用在普通 Windows 用户会话启动
- **THEN** 使用 `%LOCALAPPDATA%\EchoBook\WebView2` 作为数据目录
- **AND** 日志记录实际使用的目录

#### Scenario: 默认目录不可写

- **WHEN** 默认目录无法创建或不可写
- **THEN** 应用改用 `%TEMP%\EchoBook\WebView2` 重试
- **AND** 日志记录回退原因与新目录

### Requirement: 打包后的桌面端默认可连本机后端

桌面端在没有保存过地址、也没有注入 `VITE_API_BASE_URL` 时 SHALL 默认请求 `http://127.0.0.1:18080`。

#### Scenario: 首次打开且后端在运行

- **WHEN** 用户首次打开桌面应用，本机 dev-lite 后端监听 18080
- **THEN** 书架请求成功，不出现 `Failed to fetch`

#### Scenario: 后端未运行

- **WHEN** 桌面端探测 `/api/v1/meta` 失败
- **THEN** 顶部显示可读的连接错误与「服务器」设置入口
- **AND** 不出现整页空白

### Requirement: 启动冒烟脚本必须验证日志而非只看进程

`scripts/smoke_desktop_exe.mjs` SHALL 在判定存活时同时确认启动日志包含 `setup ok`。

#### Scenario: 进程存活且日志正常

- **WHEN** exe 启动后等待 N 秒仍存活，日志出现 `setup ok`
- **THEN** 脚本 exit 0 并打印日志路径

#### Scenario: 进程秒退

- **WHEN** exe 启动后快速退出
- **THEN** 脚本 exit 1 并输出启动日志尾部

### Requirement: 统一的设计令牌

系统 SHALL 在全局层定义一套设计令牌，覆盖颜色、字号层级、间距、圆角与阴影；所有页面必须引用令牌，不得在页面组件中直接写与令牌冲突的硬编码色值。

#### Scenario: 页面引用同一套令牌

- **WHEN** 打开任意一个业务页面
- **THEN** 主色、正文色、背景色、边框色、圆角与阴影来自同一组全局令牌
- **AND** 页面之间不出现两套不同的主色或圆角

### Requirement: 一致的应用外壳

系统 SHALL 为所有登录后页面提供一致的外壳：品牌区、页面标题区（标题 + 一句说明 + 可选操作）、内容容器与空态样式；内容在桌面居中对齐且最大宽度一致。

#### Scenario: 页面标题与内容对齐

- **WHEN** 用户在书架、讲述、会话、记忆、成稿、目录、预览之间切换
- **THEN** 标题的字体层级、左边界与最大宽度保持一致
- **AND** 每个页面都有可读的空态提示

### Requirement: 八个页面完成重做

登录、书架、讲述、会话、记忆、成稿、目录、预览八个页面 SHALL 使用新的设计语言重做；业务流程与现有路由保持不变。

#### Scenario: 新视觉下主流程仍可走通

- **WHEN** 用户登录后依次完成建书、文字讲述、照片上传、会话追问、记忆确认、生成成稿、生成目录、生成 PDF 预览
- **THEN** 每一步都有清晰的当前状态与下一步操作
- **AND** 原有 Playwright 功能用例全部继续通过

### Requirement: 桌面与移动双端布局

系统 SHALL 在 ≥1024px 桌面宽度与 390px 移动宽度下都可正常使用：移动端使用底部导航、单列卡片、可触达的主操作；桌面端使用顶部导航与双栏/多列布局。

#### Scenario: 390px 下完成建书与讲述

- **WHEN** 视口宽 390px，用户进入书架并新建一本书、提交一段讲述
- **THEN** 底部导航可见、桌面导航隐藏
- **AND** 新建与提交按钮完整可见且可点击

### Requirement: 视觉回归基线

系统 SHALL 提供 Playwright 视觉回归用例，覆盖 8 个桌面页面与不少于 4 个移动页面；截图禁用动画与光标，第二次运行与基线一致。

#### Scenario: 视觉回归稳定通过

- **WHEN** 执行视觉回归用例两次
- **THEN** 两次结果一致，差异在设定的像素比例阈值内
- **AND** 基线文件随仓库提交，供后续改动对比

### Requirement: 不新增运行时依赖

本次重做 SHALL 不引入新的运行时 npm 依赖；字体使用系统字体栈，不使用外部字体或图标 CDN。

#### Scenario: 离线可用

- **WHEN** 在无外网环境下打开应用
- **THEN** 页面不发起字体、图标或样式的外部请求
- **AND** 视觉不因缺失外部资源而崩坏

### Requirement: 会话页显示 AI 状态

系统 SHALL 在会话页显示当前 AI 模式：后端 AI 运行时可用时显示「AI 已接入 · <model>」，不可用时显示「AI 未配置 · 本地回复」。页面显示的状态 SHALL 与实际生成器装配同源，不得出现实际调用真实 LLM 而页面显示未配置（或相反）的情况。

#### Scenario: 未配置 key

- **WHEN** 后端未配置 `echobook.ai.api-key`，或 key 为空/仅空白，或 `echobook.ai.base-url` 被显式配置为空，或 `echobook.ai.enabled=false`
- **THEN** `/api/v1/meta` 返回 `ai.mode=stub`
- **AND** 会话页显示「AI 未配置 · 本地回复」

#### Scenario: 已配置 key

- **WHEN** 后端启用 AI 且 `echobook.ai.api-key` 非空白，且 `echobook.ai.base-url` 为非空（显式配置或使用默认端点）
- **THEN** `/api/v1/meta` 返回 `ai.mode=llm` 与当前生效的 `ai.model`
- **AND** 会话页显示「AI 已接入 · <model>」

#### Scenario: 状态请求失败

- **WHEN** `/api/v1/meta` 请求失败或字段缺失
- **THEN** 会话页不显示状态，不阻塞会话输入与 SSE

### Requirement: meta 不泄露密钥

系统 MUST NOT 在 `/api/v1/meta` 返回 API key、base-url 或任何凭据。

#### Scenario: 未登录访问 meta

- **WHEN** 任意客户端请求 `/api/v1/meta`
- **THEN** 响应只含 app/version/profile/java/capabilities/ai，不含 key

### Requirement: 顶部导航活动态使用主色下划线

系统 SHALL 用主色短下划线与加粗表示当前导航项，不使用深色整块背景。

#### Scenario: 活动项与非活动项可区分

- **WHEN** 用户在书架或任一子页面
- **THEN** 对应导航项文字变深、加粗并出现主色下划线
- **AND** 其余导航项保持墨色正文与透明背景

#### Scenario: 键盘焦点可见

- **WHEN** 用户用 Tab 键聚焦导航链接
- **THEN** 链接显示 2px 主色焦点轮廓

### Requirement: 移动端 tabbar 使用设计令牌

系统 SHALL 让移动端底部 tabbar 的背景、文字与活动色来自设计令牌，不使用 Vant 默认蓝色。

#### Scenario: 窄屏活动项

- **WHEN** 视口宽度 ≤768px 且用户在某页
- **THEN** tabbar 背景为纸色、文字为墨色、活动项为主色且加粗并有 2px 短线

### Requirement: 底部 tab 选中项与当前页面一致

系统 SHALL 让底部 tabbar 的选中项反映当前页面；无书上下文时只有「书架」选中。

#### Scenario: 书架页

- **WHEN** 用户在书架页且尚未进入任何书
- **THEN** 底部只有「书架」为活动态
- **AND** 点击其他 tab 不会把选中态错配到别的项

### Requirement: AI 状态与运行时装配同源

系统 SHALL 使用与生成器装配相同的判定来确定 `/api/v1/meta` 的 `ai.mode`；只配置了 key 且使用默认端点时，状态 SHALL 为 `llm`，不得误报为 `stub`。

#### Scenario: 只配置 key 并使用默认端点

- **WHEN** 后端只配置了非空白的 `echobook.ai.api-key`，未显式配置 `echobook.ai.base-url`
- **THEN** 运行时实际装配真实 LLM 生成器
- **AND** `/api/v1/meta` 返回 `ai.mode=llm`，而不是 `stub`
