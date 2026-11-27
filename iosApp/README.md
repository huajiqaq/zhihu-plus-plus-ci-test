# iOS 宿主

SwiftUI 只嵌入一个 `ComposeUIViewController`。启动页、主题、页面、账号、主栈和分栏均来自共享模块。工程支持 arm64 iOS 与模拟器；设备包可在 Intel 或 Apple Silicon Mac 上构建，arm64 模拟器验收使用 Apple Silicon。运行状态须在对应平台核验。

## 构建

使用 macOS、与仓库 Kotlin 版本兼容的 Xcode、JDK 21 和项目要求的 Android SDK；运行 arm64 模拟器需要 Apple Silicon。按[上游补丁维护](../docs/upstream-dependency-patches.md)准备工具链；Xcode 的 Run Script 必须能访问这些工具。直接打开 `ZhihuPlusPlus.xcodeproj`，无需生成工程或安装 CocoaPods。

在仓库根目录构建 ARM64 模拟器包（部署目标 iOS 16；不需要证书或设备）：

```sh
xcodebuild -project iosApp/ZhihuPlusPlus.xcodeproj -scheme ZhihuPlusPlus \
  -configuration Debug -destination 'generic/platform=iOS Simulator' \
  CODE_SIGNING_ALLOWED=NO build
```

要单独检查 `iosArm64` 链接，将 destination 换为 `generic/platform=iOS`；未签名产物不可当作真机验收。Xcode 在编译 Swift 前通过[官方直接集成](https://kotlinlang.org/docs/multiplatform/multiplatform-direct-integration.html)调用 `:shared:embedAndSignAppleFrameworkForXcode`，由 SDK/配置选择 `Shared.framework` 并同步 Compose 资源。该任务依赖 Xcode 环境，不要单独在 Windows 上调用。

`.app` 应包含 `compose-resources/`、`misc/emoji_mapping.json`、`misc/emojis/`、`LICENSE` 和 `aboutlibraries.json`。在获准的已安装模拟器中核验启动和资源加载；「开源许可」使用 Android Lite 依赖清单（`:app:prepareLibraryDefinitionsLiteDebug`），不等于完整 iOS 依赖审计。应用本身使用[仓库 AGPL-3.0-only 许可证](../LICENSE)。

## 手动 CI 验收

只编译时使用 `Build Check`，选择 `target=ios`：在 macOS runner 构建未签名模拟器应用，不启动模拟器或运行回归。编译成功不代表设备交互已验收。

现有 `Pull Request Check` 工作流默认不运行 iOS。手动选择 `checks=ios` 可只重验 iOS；`checks=all` 并开启 `apple_release` 则一并验收 Apple Release。`ios_stage=all` 默认运行两项，任一失败都会使聚合门禁失败；仅重验失败阶段时可选 `release` 或 `simulator`，单项成功不代表完整 iOS 验收。两项职责分别为：

- `release`：使用内存较大的 Intel 宿主交叉链接优化的 `Release` / `iosArm64`。检查应用身份、arm64、资源与调试协议隔离后生成 `Payload/ZhihuPlusPlus.app` 结构的 unsigned IPA，并校验归档结构、CRC 和内容。它未签名，不代表真机可安装、已通过运行验收或可提交 App Store。
- `simulator`：两个独立 job 均使用 Apple Silicon `macos-26`。构建 job 在临时工程副本生成 XCTest target，执行 Debug `build-for-testing`；成功后归档可搬迁的 `Build/Products`（含唯一 `.xctestrun`），保留可执行位与树内相对链接。测试 job 不安装 Gradle/Haxe，只通过 `-xctestrun test-without-building` 在本任务创建的 Simulator 检查登录说明展开/收起、游客进入外观及返回；不依赖 Release 构建，不注入生产调试协议，不使用真实账号。结束后删除本任务 Simulator。

验收证据上传为 Actions 制品 `iOS Acceptance-release-<attempt>`、`iOS Acceptance-simulator-build-<attempt>` 和 `iOS Acceptance-simulator-test-<attempt>`。Release 成功时提供未签名 IPA 和 `SHA256SUMS`；Simulator 的结论以实际执行的 XCTest 结果为准。失败时也会上传已生成的日志，不能仅凭制品存在判断通过。对应脚本为 [verify-ios-acceptance.py](../.github/scripts/verify-ios-acceptance.py)，运行时必须指定 `--stage release|simulator-build|simulator-test`；模拟器阶段另需 `--handoff` 目录。`--self-check` 只做本地静态与合成归档校验。该流程不创建公开发布。

模拟器交接制品 `ios-simulator-products-<run_id>-<attempt>` 仅由成功构建上传，测试 job 按 producer 输出的不可变 artifact ID 下载，并核对归档 SHA-256、commit、仓库、workflow、run ID、Xcode/SDK 和 arm64 架构；拒绝越界路径与依赖构建机临时目录的运行路径。只接受同一次 workflow run；“Re-run failed jobs” 可以复用更早 attempt 成功的构建，不要求 producer attempt 等于当前 attempt。制品保留 7 天；过期或宿主 Xcode/SDK 已变更时需要重新运行构建，不能跳过校验。

## 输入与平台边界

SwiftUI `.ignoresSafeArea(.all)` 将整个窗口交给 Compose；`OnFocusBehavior.DoNothing` 禁止控制器另行抬升整个窗口。共享页面按 `WindowInsets` 消费安全区及 IME。不要在宿主再加键盘高度、`imePadding()` 或固定底距。

- 在模拟器关闭「I/O → Keyboard → Connect Hardware Keyboard」，用设置搜索核验屏幕中文键盘的拼音选词、退格、插入点和结果；重连后区分硬件键盘的方向键、输入和退格。离屏回调、粘贴或截图不能代替真实输入。
- 登录、长文编辑和评论输入须能滚到键盘及候选栏上方。核验键盘收放和横竖屏切换后的安全区、末行、选区、草稿与阅读位置，不整体抬升顶栏、裁切正文或留下重复底距。
- 创作和评论核验使用隔离合成数据，不提交内容或发送评论；登录页只输入测试数字，不发送验证码、不登录。缺少输入环境或合成数据时记录未验证。

本地系统通知走启动期 delegate 和共享账号检查，不配置 APNs，不保证 iOS 挂起或退出后轮询。普通网页使用 WKWebView，明确选择「在浏览器打开」才外跳。

本地内容与过滤规则已有 Room 持久化实现，使用 `BundledSQLiteDriver` 和共享 schema、迁移。两个数据库位于应用 Documents 目录中的 `local-content.db` 与 `content-filter.db`，分别保存本地内容任务、结果、行为等数据，以及曝光、打开记录和关键词、用户、问题作者、主题等屏蔽规则。Documents 目录不可用时明确失败，不退回临时库或空库；具体写入、迁移与重启恢复仍须在对应运行环境核验，不能仅凭页面打开或编译成功判断。

「阅读与排版 → 翻页」复用共享翻页距离、参考线、首尾切换回答和可拖拽悬浮按钮；按钮默认关闭，开启后仅在支持翻页的页面、宿主活跃且软件键盘未显示时出现，并避让安全区。回答切换手势复用共享上下/左右滑动实现及既有偏好。音量键翻页和专用外接键盘翻页快捷键未接入，不显示音量键开关。

「导航与交互 → 分享操作」的系统分享使用 `UIActivityViewController` 发送现有链接或 Markdown 文本，iPad 采用当前窗口内的 popover 锚点；复制链接仍走剪贴板。HTML 和图片导出尚未接入，不开放对应入口。构建检查只覆盖编译与链接，不代表这些交互已通过模拟器或实机验收。
