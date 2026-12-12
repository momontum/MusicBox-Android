# MusicBox Android

独立 Android 音乐播放器工程。Python 通过 Chaquopy 嵌入 APK，不需要电脑端服务。

## 已完成

- 扫描并播放设备上的本地音乐，使用 Media3 播放服务
- 本地歌曲搜索、收藏、歌单与播放历史
- GitHub Actions 执行 `testDebugUnitTest`、构建 Debug APK，并上传 APK artifact

## 当前状态

Alpha 3 的本地音乐库功能已进入 `main`。最近一次已验证的 GitHub Actions 构建通过了单元测试和 Debug APK 构建；尚未完成真机验收。

在线音乐仍处于接口骨架阶段。网易云音乐、QQ 音乐、酷狗、酷我和 Apple Music 的适配器目前都是占位实现，尚不能搜索或播放在线内容，也没有取得平台凭证。缓存策略目前只定义了 500 MiB 的默认值，尚未接入实际缓存引擎；永久下载功能也尚未实现。

## 下一步阻碍

真实在线搜索与播放需要各平台允许使用的 API、对应授权和凭证。拿到这些条件后，按平台条款逐个接入并验证。Apple Music Android 播放应使用官方支持的 MusicKit 能力；不绕过 DRM、付费墙、认证或平台访问限制。

## 自动构建

GitHub Actions 在 push 到 `main`、针对 `main` 的 pull request 或手动触发时执行构建。成功后可从 Actions 运行详情页下载 Debug APK artifact；artifact 保留 14 天。

## 平台合规

各平台对元数据、封面、歌词、在线播放和永久下载分别设有权限要求。接入前需确认对应授权与使用条款；不得通过 Python 提取 DRM 音频。
