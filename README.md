# WebScreenSaver 网页屏保

把任意网页、图片、视频变成安卓电视屏保或动态壁纸。

> Turn any webpage, image API or video API into an Android TV screensaver or live wallpaper.

## 功能

- **三种内容**：网址（WebView 渲染）、图片 API（随机 / 单张，轮播或静态）、视频 API（流媒体播放，循环或轮播）
- **双通道**：每个条目都可以设为屏保（Daydream）和动态壁纸（WallpaperService），两者互不干扰
- **轮播 / 循环**：图片轮播带预加载和淡入淡出；视频循环每次重新解析地址，轮播按间隔切换
- **静音开关**：视频条目可单独静音
- **6 个预设**：我的时钟、黑客帝国、ACG 动态壁纸、随机风景壁纸、随机风景视频、Bad Apple
- **全设备**：电视、盒子、手机，横屏竖屏都能用；遥控器、鼠标、触摸都支持
- **跟随系统主题**：深色 / 浅色自动切换
- **登录一次，到处生效**：在设置里打开网页登录后，屏保里的同一个页面保持登录状态（Cookie 与 localStorage 共享）
- **纯净**：无日志、无广告

## 安装

从 [Releases](https://github.com/pixcati/WebScreenSaver/releases) 下载最新版 APK（`WebScreenSaver-<版本>-debug.apk`），安装后：

1. 添加条目：填网址或图片 / 视频 API 地址，选类型
2. 点「屏保」或「壁纸」设为对应通道
3. 屏保：在系统「设置 → 屏保」里选择 WebScreenSaver；壁纸：用「打开壁纸选择器」或系统动态壁纸入口选择

提示：如果切换壁纸后桌面没有变化，可以先换成其他动态壁纸，再换回来。

## 构建

需要 JDK 21、Android SDK（API 34）、Gradle 8.7：

```sh
./build.sh
```

`build.sh` 会生成 debug APK。也可以直接用 Gradle：`gradle assembleDebug`。

## 参与贡献

欢迎提 Issue 和 Pull Request。Fork 后修改，提交 PR 即可。

## 开源协议

[MIT License](LICENSE)
