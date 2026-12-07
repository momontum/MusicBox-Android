# MusicBox Android

独立 Android 音乐播放器工程。Python 通过 Chaquopy 嵌入 APK，不需要电脑端服务。

## 已确认需求
- 五个平台适配框架：网易云音乐、QQ 音乐、酷狗音乐、酷我音乐、Apple Music
- 仅接入用户有权访问且平台条款允许的接口与内容
- 在线播放临时缓存与永久下载目录隔离
- Smart 缓存默认 500MB；Auto 音质只选择音乐源实际提供的码率
- 不绕过 DRM、付费墙、认证或平台访问限制

## 当前状态
早期开发骨架；平台适配器尚未接入真实 API，未取得平台凭证，也未完成 APK 编译和设备测试。

## 自动构建
GitHub Actions 在 push 到 main 或手动触发时构建 Debug APK。成功后在 Actions 运行详情页的 Artifacts 下载。

## 平台合规
各平台元数据、封面、歌词、在线播放和永久下载权限需分别确认。Apple Music Android 授权/播放应使用官方支持的 MusicKit 能力；不得通过 Python 提取 DRM 音频。
