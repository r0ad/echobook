# EchoBook 界面（桌面 + Web + 移动端）

Vue 3 + Vite + TypeScript + Pinia + Vue Router + Element Plus，一套代码服务 Web 和 Tauri 2 桌面壳。
窄屏（≤768px）使用 Vant Tabbar 提供底部导航；Android debug APK 已构建，iOS 需 macOS。

## 本地运行

后端（dev-lite，固定 18080；8080 落在 Windows 保留端口段）：

```bash
cd ../server
./mvnw -DskipTests package
java -jar eb-bootstrap/target/eb-bootstrap-0.1.0-SNAPSHOT.jar \
  --spring.profiles.active=dev-lite --server.port=18080
```

前端：

```bash
cd app
pnpm install
pnpm dev          # http://127.0.0.1:5173
```

Vite 把 `/api` 代理到 `http://127.0.0.1:18080`，可用 `ECHOBOOK_API_URL` 覆盖。
dev-lite 启动时会自动建演示账号 `demo@echobook.local / demo1234` 与一本示例书；首次打开会进登录页，登录后按 JWT 访问接口。

## 桌面连接后端（打包后）

打包后的 Tauri 应用没有 Vite 代理，相对路径会落到 WebView 自身来源，必须显式指定后端地址：

1. 打开应用，点顶栏右侧「服务器」，填入 `http://127.0.0.1:18080`（或你的自托管地址），先点「测试连接」确认可达（显示「连接成功 · 回声册 <版本>」），再保存；地址存在 `localStorage`，重启仍生效；清除则回到同源/开发代理。
2. 或在构建时注入：`VITE_API_BASE_URL=https://your-host pnpm tauri build`（运行期设置优先于构建期）。

后端已默认放行 Tauri 来源（`http://tauri.localhost`、`https://tauri.localhost`、`tauri://localhost`）与本地 5173；自托管到其它域名时改 `ECHOBOOK_CORS_ALLOWED_ORIGINS`（逗号分隔），否则浏览器会拦跨源请求。

### 连不上时按顺序排查

| 现象 | 多半是 | 处理 |
|---|---|---|
| 测试连接立刻失败 | 地址写错/端口不对 | 确认 `http://<host>:<port>`，本机默认 18080（Windows 保留 8001–8100） |
| 「网络不可达」 | 后端没启动 | `cd server && ./mvnw spring-boot:run -Dspring-boot.run.profiles=dev-lite` |
| 「连接超时（5 秒）」 | 防火墙/跨网段 | 同网段直连，或临时放行端口 |
| 「HTTP 403」且测试通过业务失败 | CORS 未放行 | 把应用来源加进 `ECHOBOOK_CORS_ALLOWED_ORIGINS` 并重启后端 |
| 「响应不是回声册接口」 | 端口被别的服务占用 | 换端口或停掉占用进程 |

## 命令

| 命令 | 作用 |
|---|---|
| `pnpm dev` | 开发服务器 |
| `pnpm build` | `vue-tsc --noEmit` + 生产构建 |
| `pnpm test` | Vitest 单元测试（`src/**/*.test.ts`） |
| `pnpm e2e` | Playwright 全链（Edge；自起 vite，复用或自起 18080 后端） |
| `pnpm tauri dev` | Tauri 桌面窗口（需 Rust 工具链） |
| `pnpm tauri build` | 桌面安装包（需签名/图标） |

## AI 状态

会话页顶部显示当前 AI 模式：后端配置了 `ECHOBOOK_AI_API_KEY` 时是「AI 已接入 · deepseek-v4-flash」，未配置时是「AI 未配置 · 本地回复」。状态来自 `/api/v1/meta` 的 `ai` 字段，不暴露 key；取不到就隐藏，不影响会话。

## 导航与 tab

- 顶部导航：活动项用主色 2px 短线 + 加粗，非活动项为墨色正文，不用深色整块底。
- 移动端底部 tabbar：背景/文字/活动色来自设计令牌；活动项主色 + 加粗 + 2px 短线；无书时只有「书架」选中。
- 两者都保留 `:focus-visible` 焦点轮廓。

## 设计与视觉基线

- 令牌：`src/styles/tokens.css`（纸/墨/线条/强调色、间距、圆角、阴影、中英字体栈，并把 Element Plus 变量映射到 `--eb-*`）；单测 `src/styles/tokens.test.ts` 守住键名。
- 外壳：`src/components/AppShell.vue`、`PageHeader.vue`、`EmptyState.vue`、`SectionCard.vue`；页面只写内容，导航/页头/空态共用。
- 视觉语言：暖纸底 + 墨色字、衬线标题、细边框卡片、书架书脊；桌面顶栏导航，≤768px 改 Vant 底部五入口。
- 视觉回归：`e2e/visual/visual.spec.ts`（桌面 8 页 + 移动 4 页，API 全 mock、禁用动画、`maxDiffPixelRatio: 0.02`）。
  - 生成基线：`pnpm exec playwright test --project=visual --update-snapshots`
  - 校验：`pnpm exec playwright test --project=visual`
  - 基线在 `e2e/visual/visual.spec.ts-snapshots/`，跨 OS 字体不同会导致漂移；当前基线为 Windows/Edge。

## 页面

`/` 书架 → `/books/:id` 讲述（文字 + 照片）→ `conversation` 追问 → `memory` 记忆 → `draft` 成稿 → `outline` 目录 → `preview` PDF。

## 移动端（窄屏）

- 断点：`max-width: 768px`。底部显示 Vant `Tabbar`（书架 / 讲述 / 会话 / 记忆 / 目录），顶栏横向导航隐藏。
- 桌面（>768px）不渲染底部导航，视觉不变。
- 移动端 E2E：`pnpm exec playwright test --project=mobile`（390×844、触屏，走「建书 → 讲述 → 目录」）。
- 真机安装后需把 `VITE_API_BASE_URL` 指向可访问的后端（见 `.env.android.example`）。

## Android（debug APK）

前置：JDK 21（Android Studio 自带 JBR 即可）、Android SDK（platform 35+、build-tools 35+、NDK 27+）、
Rust 已装 `aarch64-linux-android` target。

```bash
cd app
export JAVA_HOME="<Android Studio>/jbr"
export ANDROID_HOME="<Android SDK>"
export NDK_HOME="$ANDROID_HOME/ndk/<版本>"
export VITE_API_BASE_URL="http://10.0.2.2:18080"   # 模拟器；真机换成宿主机局域网 IP
pnpm tauri android build --debug --apk --target aarch64
```

产物在 `src-tauri/gen/android/app/build/outputs/apk/aarch64/debug/`，用
`../scripts/check_android_apk.sh` 断言包名 / 版本 / minSdk。

- 后端要能被设备访问：模拟器用 `10.0.2.2` 指向宿主机；真机需后端 `--server.address=0.0.0.0` 且在同一局域网。
- 模拟器是 x86_64 时把 `--target` 换成 `x86_64`，产物在 `.../apk/universal/debug/`。
- debug 的明文 HTTP 由 `app/src-tauri/gen/android/app/src/debug/AndroidManifest.xml` 打开（`usesCleartextTraffic` + `network_security_config.xml`），release 不合并该文件、保持默认禁止明文。
- 模拟器上若出现 `Failed to fetch`，先清掉系统代理：`adb shell settings put global http_proxy :0`——WebView 会走全局代理，`127.0.0.1:10808` 在模拟器内不可达。已在 x86_64 模拟器实测书架加载《我的一生》。
- 构建若报 MSVC `D8050`（命令行过长/C 调试记录），把 `CARGO_TARGET_DIR` 指到短路径（如 `I:/eb-target`）并设 `CARGO_PROFILE_DEV_DEBUG=0`。

## 验证干净检出可构建（Android）

`fix-android-wrapper-jar` 之后，用一条命令证明「只靠已提交的文件」也能构建：

```bash
export JAVA_HOME="<Android Studio>/jbr"
export ANDROID_HOME="<Android SDK>"
export NDK_HOME="$ANDROID_HOME/ndk/<版本>"
bash scripts/verify_clean_checkout.sh          # 3–6 分钟
bash scripts/verify_clean_checkout.sh --print-plan   # 只看步骤，不联网
```

做法：`git worktree add --detach HEAD` 检出当前提交到 `.tmp/` 下的临时目录（不带未提交文件），
在隔离的 `CARGO_TARGET_DIR` 里安装依赖、构建 debug APK，再用 `check_android_apk.sh` 断言包名/版本/minSdk。
缺 SDK/NDK/Rust target 时脚本以非 0 退出并点名缺哪项，不会假通过；`--keep` 保留临时目录便于排查。

## Android release（签名 AAB）

签名材料只从环境变量读，keystore 不进仓库。缺任一变量时 `tauri android build` 仍会成功，但产物未签名，Gradle 日志会明确提示「release 产物未签名，不能上架」。

```bash
# 1) 准备 keystore（只做一次；别提交）
keytool -genkeypair -v -keystore release.jks -alias echobook \
  -keyalg RSA -keysize 2048 -validity 10000

# 2) 导出签名变量（本地临时；CI 用 secret）
export ECHOBOOK_ANDROID_KEYSTORE_PATH="I:/path/to/release.jks"
export ECHOBOOK_ANDROID_KEY_ALIAS="echobook"
export ECHOBOOK_ANDROID_KEYSTORE_PASSWORD="<store-pass>"
export ECHOBOOK_ANDROID_KEY_PASSWORD="<key-pass>"

# 3) 构建 AAB（默认产物）与 release APK
cd app
pnpm tauri android build --target aarch64

# 4) 断言 AAB 存在、>1MB、已签名
bash ../scripts/check_android_release.sh --require-signed
```

产物：

- AAB：`src-tauri/gen/android/app/build/outputs/bundle/universalRelease/app-universal-release.aab`
- APK：`src-tauri/gen/android/app/build/outputs/apk/universal/release/app-universal-release.apk`

`check_android_release.sh` 用 `jarsigner -verify` 的退出码判断签名；自签名证书会出现 PKIX 警告，脚本按「本地/自签名证书」提示，不代表可以直接上架——正式发布要换成 Google Play 认可的签名密钥。
CI 中把四个变量放进 secret，并把 keystore base64 解码到 runner 的临时目录，构建后立即删除。

## iOS（需要 macOS + Xcode）

Windows 既不能 `tauri ios init`，也不能构建 iOS。以下步骤只能在 macOS 上执行，本机未验证，不要宣称已通过。

前置：Xcode + Command Line Tools、Node 24/pnpm、Rust 目标：

```bash
rustup target add aarch64-apple-ios aarch64-apple-ios-sim
```

```bash
cd app
pnpm install
# 可选：先校验配置（Windows 也能跑）
bash ../scripts/check_ios_config.sh

# 生成/刷新 iOS 工程（首次会写 src-tauri/gen/apple）
pnpm tauri ios init

# 模拟器运行；或 build 出 .app/.ipa（需签名）
pnpm tauri ios dev      # 或 pnpm tauri ios build
```

签名：

- `src-tauri/tauri.conf.json` 的 `bundle.iOS.minimumSystemVersion` 已设 `13.0`。
- `bundle.iOS.developmentTeam` 留空时只能跑模拟器；真机/上架要填 Apple Developer Team ID，或在 Xcode 工程里选 Team。
- 证书、Provisioning Profile、App Store Connect 材料不提交到仓库。

后端地址：

- 模拟器用 `http://127.0.0.1:18080`（Mac 本机）。
- 真机用 Mac 的局域网 IP（见 `app/.env.ios.example`），且后端要监听 `0.0.0.0`。
- iOS 的 App Transport Security 默认拒绝明文 HTTP：开发期需给 Info.plist 加 ATS 例外，正式环境应上 HTTPS。

## 已知边界

- 登录已接（邮箱+密码、JWT、BCrypt）；找回密码、邮箱验证、OAuth、邀请注册尚未做。
- 照片只上传、列表展示，尚未进入 PDF 排版。
- 会话为 SSE 回放最后一条回复；逐字流式生成是 P2。
- Element Plus 全量引入，主包约 1 MB；后续按需引入或拆包。


## Windows 安装包

```bash
cd app
pnpm tauri build
```

产物：

- `src-tauri/target/release/bundle/nsis/EchoBook_<version>_x64-setup.exe`
- `src-tauri/target/release/bundle/msi/EchoBook_<version>_x64_zh-CN.msi`（另有 en-US）

校验脚本：`bash scripts/check_desktop_bundle.sh`（断言版本与尺寸）。
安装包未签名，Windows SmartScreen 会提示「未知发布者」；本轮不发布，仅本地验证。
macOS 需在 macOS 上执行 `pnpm tauri build`，当前未验证。

## 启动日志与无法打开排查（Windows）

打包后的桌面端启动时会把过程写到启动日志：

- `%LOCALAPPDATA%\EchoBook\logs\startup.log`（若 `LOCALAPPDATA` 不可写，回退到 `%TEMP%\EchoBook\logs\startup.log`）
- 正常启动会写入 `setup ok`；崩溃会写入 `panic: ...` 与 `run failed: ...`
- 可用 `ECHOBOOK_WEBVIEW_DATA_DIR` 指定 WebView2 用户数据目录；默认 `%LOCALAPPDATA%\EchoBook\WebView2`，不可写时回退 `%TEMP%`
- 打包桌面默认连 `http://127.0.0.1:18080`；连不上时界面顶部会出现提示，可点「设置服务器」改成实际地址

双击没反应时，按顺序：

1. 打开 `startup.log`，看最后一行是 `setup ok` 还是 `panic:`；把最后 10 行发给维护者。
2. 确认没有安全软件拦截 WebView2 创建 `%LOCALAPPDATA%\EchoBook\WebView2`。
3. 用 `ECHOBOOK_WEBVIEW_DATA_DIR=D:\EchoBookData` 启动再试。
4. 确认后端已在 `18080` 监听：`curl http://127.0.0.1:18080/api/v1/meta`。

```bash
node scripts/smoke_desktop_exe.mjs --exe app/src-tauri/target/release/echobook.exe --wait-ms 6000 --require-log
```

`--require-log` 要求进程存活且日志含 `setup ok`；缺日志或启动即崩会非 0 退出。

## 启动冒烟（Windows）

```bash
# 需先构建：cd app && pnpm tauri build --no-bundle
node ../scripts/smoke_desktop_exe.mjs            # 默认找 app/src-tauri/target/release/echobook.exe
node ../scripts/smoke_desktop_exe.mjs --exe <path> --wait-ms 6000
```

- `OK:` 进程在等待期内存活；`FAIL:` 启动即退；`SKIP:` 没有产物，或在 DSH 沙箱内（WebView2 数据目录写不进，exit 101）。
- 只证明「起来后没有立刻崩」，不证明界面渲染正确；界面正确性由 Playwright 全链覆盖。
