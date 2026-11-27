# 浏览器版

通过 Kotlin/Wasm 运行共享 `ZhihuMain`、导航、阅读和评论页面。使用支持 WebAssembly GC 的现代浏览器；这是实验性宿主，不是 Android APK 的网页包装。

## 启动

支持两个入口，请根据是否自行启动开发服务器选择：

- 本地：<http://127.0.0.1:8080/>，或 `http://127.0.0.1:8080/index.html`。
- GitHub Pages：<https://zly2006.github.io/zhihu-plus-plus/>，或 `https://zly2006.github.io/zhihu-plus-plus/index.html`；需先完成下述部署，源码构建本身不会发布网站。

本地开发使用 Node.js 24（含 npm）和 [JDK 21](../README.md#开发构建)，再在仓库根目录执行（Windows 使用 `gradlew.bat`）：

```sh
./gradlew -PzhihuUpstreamPatches=false -Pkotlin.daemon.jvmargs=-Xmx4g :webApp:wasmJsBrowserDevelopmentRun
```

开发服务器仅监听 `127.0.0.1:8080`。Node/npm 使用本机工具链；生产优化所需 Binaryen 由 Kotlin 插件从 settings 中限定的官方发行源取得。

### 生产构建与 GitHub Pages

```sh
./gradlew -PzhihuUpstreamPatches=false -Pkotlin.daemon.jvmargs=-Xmx4g :webApp:wasmJsBrowserDistribution
```

将 **`webApp/build/dist/wasmJs/productionExecutable/` 的完整内容**作为站点分发，包括 `index.html`、带内容哈希的 JavaScript/Wasm、Compose 资源、导出模板、许可证文件和 `zhihu-web-bridge.user.js`，不要只上传 HTML/JS。页面使用相对资源地址和 hash 路由，可直接部署到 `/zhihu-plus-plus/`，无需改 `base` 或添加 404 路由回退。生产 source map 留在本地构建目录，不随站点发布。

首屏在应用下载、编译期间显示原生加载状态，失败可重试；加载完成后由共享 UI 接管。哈希资源可复用浏览器缓存，实际传输体积和缓存时长仍取决于托管服务的压缩与 HTTP 头，不能用磁盘文件大小代替下载耗时。

首次启用时，由 `zly2006` 或具备仓库 maintain/admin 权限的维护者，在 GitHub 的 **Settings → Pages → Build and deployment → Source** 选择 **GitHub Actions**；仅有 write 权限未必能修改该设置。之后在 Actions 中手动运行 Pages 发布工作流，选择 `master`。本地构建成功不代表 Pages 已启用或部署成功，应以发布任务结果为准。

后续版本使用同一发布流程，完整替换静态分发。生产构建同步生成 `web-version.json` 与 HTML 构建标识；「设置 → 系统与更新 → 检查更新」只匿名读取当前站点的版本清单，发现更新后由用户先保存输入、再确认刷新。刷新保留 hash 地址和已保存的网站数据，不自动刷新、清缓存或安装 Service Worker；开发版不把本地源码当已发布版本。

## 页面地址

应用导航同步到可读的 hash 地址。复制地址或刷新可恢复对应页面与主页签，例如 `#/settings/appearance?tab=daily`、`#/answer/23?tab=follow&from=question%2F12`。只有已提交的搜索进入地址，不把输入草稿、账号、缓存正文或页面访问 ID 写入 URL。浏览器前进/后退与应用返回使用同一导航状态。

已支持的知乎业务链接保留在应用内；原生 App 本应独立打开的网页，在浏览器里打开新标签页，不改变原页面的 hash 或前进/后退历史。弹窗被拦截时可手动重试。私信、任意外部网页及内部交接不生成可分享路由；无效地址会提示并返回默认入口。

## 独立请求桥

浏览器不能直接发送原生客户端的 Cookie、UA 或跨域请求。网络读取通过单独安装的 [油猴脚本源码](../misc/zhihu-web-bridge/zhihu-web-bridge.user.js) 完成，分发包也带有同名文件。

脚本安装地址（对应服务启动或部署后可用）：

- Pages：<https://zly2006.github.io/zhihu-plus-plus/zhihu-web-bridge.user.js>
- 本地：<http://127.0.0.1:8080/zhihu-web-bridge.user.js>

**当前脚本版本是 `1.0.0`。若已安装旧 `1.1.0`，这是降版本，不能依赖自动更新：请手工用当前源码替换已安装脚本，禁用或删除所有旧副本，只保留一个启用实例，再刷新应用。**

1. 使用 Tampermonkey 5.4 或更新版本安装脚本。运行时只允许上述本地与 Pages 的顶层根入口及各自的 `index.html`，拒绝带用户名/密码的 URL、iframe、其他端口或路径；hash 导航不受影响。授权确认和油猴菜单均标出当前站点，请核对后再操作。`https://www.zhihu.com/signin` 的精确匹配仅供 `GM_cookie` 校验权限；脚本不在官网安装监听器。
2. 打开「登录」。扫码方式需本人在知乎 App 确认，再在本标签页确认使用此账号。二维码在本机绘制，只有本次登录签发的 Cookie 可以由油猴写入。不支持安全设置 `HttpOnly` Cookie 或不能安全展示扫码链接时，使用「备用网页」在知乎官网完成登录（包括短信），回来点击「我已授权」核对基本资料。已有官网会话无需重新设置 Cookie。
3. 遇到人机验证时，点「打开知乎验证」，手动完成官方 `unhuman` 页面，再回到弹窗点「我已授权」。只有知乎确认通过才关闭提示，原操作需自行重试。普通 403 不会冒充人机验证。

确认扫码写入会同时登录知乎官网。若此时关闭本标签页或复核失败，应用页面不会认定登录成功；已提交给浏览器的 Cookie 写入不能原子撤回，可在官网检查或退出当前账号。

**不要同时在本地版和 Pages 版扫码写入，也不要同时在知乎官网登录或切换账号。** 现有 Web Locks 只能协调同 origin 的标签页，本地 `http://127.0.0.1:8080` 与 Pages `https://zly2006.github.io` 的锁不共享，官网也不受该锁保护。写入前后的 Cookie 和身份检查不能原子阻止异源并发覆盖；这不是跨站点锁。

脚本只提供具名操作，不接受页面指定的 URL、请求头或认证 Cookie，也不允许自动跟随重定向。基本资料和历史默认拒绝，登录交互须手动激活；基本资料通过知乎的 `/api/v4/me` 核对，公共内容仍匿名读取。浏览历史另行授权，且官网与历史 API 主机都必须能核实为同一账号，否则不返回历史。页面不会取得登录 Cookie、访问令牌或扫码轮询票据。切换官网账号后须重新检查身份；登录不开放发评论、点赞、收藏和修改历史等操作。

入口路径检查是防误调用，不是浏览器的安全隔离：同属 `https://zly2006.github.io` 的其他 Pages 项目与此站同 origin，可共享存储并可能通过同源窗口或 History API 相互影响。不要把 `/zhihu-plus-plus/` 当成独立安全来源，只在信任该 origin 内容时授权。路径变化后旧请求不会发布资料或授权结果；若改变了 pathname，请重新加载受支持入口。

网页图像使用独立的普通浏览器请求，不经过账号桥；受来源跨域策略限制的图像会显示加载失败。

## 存储与平台差异

- 非敏感设置、本地历史及缓存保存在当前来源的浏览器存储中；过滤规则和本地内容库使用 IndexedDB。清理网站数据会清空这些本地记录。
- 网页阅读使用共享 HRM 渲染，不提供仅 Android/JVM 发布的提椠引擎。「外观 → 界面皮肤」支持 Material 与 Miuix，切换沿用同一页面和草稿，偏好保存在当前浏览器来源；Android Lite 仍仅提供 Material。
- 支持浏览器前进/后退、文件选择、剪贴板、共享翻页控件及回答切换手势；Android 音量键翻页不在 Web 设置中显示。图片查看支持缩放、平移、双击、可见导航按钮和键盘操作。
- 支持 HTML 下载：复用共享正文清洗与导出模板，图片优先匿名内嵌；浏览器拒绝跨域读取时保留安全原链接并提示需联网的图片数量。提示“已请求下载”不代表浏览器已经把文件保存到磁盘。文章图片/PDF 导出尚未接入。
- 浏览器通知和录音有标准 API，但当前尚未完成权限、生命周期与上传接线；后台原生爬取和 APK 安装属于不同系统能力，不以空操作冒充支持。评论、点赞、收藏及发布等写操作仍需单独的桥协议与用户授权，不能因共享页面存在就视为已支持。
- 请求桥缺失、未授权、访客、登录过期和网络失败分别处理；接口新增的未支持请求不会被伪装成成功。

开源许可由 Web 编译依赖单独生成。源码与分发遵循[仓库许可证](../LICENSE)。
