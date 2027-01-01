<p align="center">
  <img src="docs/medeo-logo-preview.svg" width="88" alt="Medeo" />
</p>
<h1 align="center">Medeo</h1>
<p align="center"><strong>你不能让我买了 VIP，还要买 VVIP，还要我买 VVVIP。</strong></p>
<p align="center">免费开源的 Android 影视播放器。跨源找片，换源续播，收藏和进度都留在本机。</p>
<p align="center">
  <a href="https://github.com/UntR/Medeo/releases/latest"><strong>下载最新版 APK</strong></a> ·
  <a href="#界面预览">界面预览</a> ·
  <a href="#更新计划">更新计划</a> ·
  <a href="#意见与反馈">意见与反馈</a> ·
  <a href="README-en.md">English</a>
</p>

> [!IMPORTANT]
> **Medeo 完全免费。如果你花钱购买了这款应用，你就被骗了。**
>
> 请从 [GitHub Releases](https://github.com/UntR/Medeo/releases/latest) 下载正式版。无需注册、购买会员或支付激活费。

## 界面预览

| 热门推荐 | 拖动预览与选集 | 设置与规则管理 |
| :---: | :---: | :---: |
| ![日间模式下的剧集推荐和分类筛选](docs/screenshots/home.png) | ![拖动进度条时的缩略图和单列选集](docs/screenshots/seek.png) | ![设置主页中的规则管理、外观和免费提示](docs/screenshots/settings.png) |

**横屏播放 · 夜间模式**　从右侧打开播放工具，调整倍速、切换线路或设置定时关闭。

![横屏播放器与夜间播放工具面板](docs/screenshots/player-landscape.png)

## 主要功能

- **找片**　浏览电影和剧集热榜，按分类筛选，或同时搜索多个已启用的数据源。个别源请求失败时，仍可查看其他源的结果。
- **换源续播**　播放出错时尝试匹配其他线路的同一集并保留进度。遇到无法确定的集名，可手动选集。
- **追剧**　按影片设置片头片尾，连播前有 5 秒倒计时。睡前可以选择播完本集、再看几集或定时停止。
- **倍速**　点倍速按钮，在画面右侧上滑加速、下滑减速。竖屏长按临时加速（默认 2×），下滑后松手锁定。再次长按并上滑到画面顶部，松手恢复 1×。
- **播放控制**　支持 0.5～3 倍速、画中画、字幕样式、音画同步和本集书签。拖动进度条时优先显示缓存中的预览图。
- **播放监控**　查看分辨率、帧率、网速和卡顿情况，结合本机播放记录选择线路。

## 安装与更新

1. 使用 Android 7.0 或更高版本，打开 [最新发布页](https://github.com/UntR/Medeo/releases/latest)，在 **Assets** 下下载以 `.apk` 结尾的文件。
2. 打开 APK，按系统提示安装。已安装同签名正式版的用户可直接覆盖升级，无需先卸载。
3. 首次启动时阅读免责声明，在「设置 → 规则管理」中选择有权使用的数据源。你也可以[查看规则说明](https://github.com/UntR/Medeo/blob/main/docs/rules/README.md)。

在「设置 → 关于软件与更新」中检查正式版更新，或查看 [v0.2.6.2 更新说明](https://github.com/UntR/Medeo/releases/tag/v0.2.6.2)。

### 画质增强预览版

[v0.2.7-beta.2](https://github.com/UntR/Medeo/releases/tag/v0.2.7-beta.2) 需手动下载安装，可从 beta.1 直接覆盖升级。播放时打开「更多播放选项 → 画质增强」，可单独或同时开启「空间超分」和「运动补帧」。两项默认关闭，仅本次播放有效。

空间超分现在也会增强原尺寸画面的细节，可暂停后用「同帧对比」查看左右差异。实验性补帧支持 24、25、30 fps 片源，减少了重复纹理处闪过的黑块。快速运动和遮挡时仍可能出现淡影。可选自动、效率或质量档，点「恢复原画」即可关闭两项增强。详见[使用说明与测试范围](docs/player-enhancement-plan.md)。

## 更新计划

**拖延症正在努力克服中**

正式版 v0.2.6.2 仍保留原有播放方式。接下来将对比骁龙和天玑设备长时间播放时的画质、耗电、温升与掉帧，再确定画质增强进入正式版的范围。

## 意见与反馈

欢迎分享使用体验、提出功能建议或报告问题。

- [提交 GitHub Issue](https://github.com/UntR/Medeo/issues/new) · [查看已有反馈](https://github.com/UntR/Medeo/issues)
- 电子邮箱：[nnericzhang@gmail.com](mailto:nnericzhang@gmail.com)

报告问题时，请尽量附上手机型号、Android 版本、Medeo 版本、复现步骤和实际现象。发送截图或日志前，请遮住个人信息、私有接口地址和访问令牌。

## 内容与隐私

Medeo 不提供或托管影视内容。搜索结果和播放地址来自你启用的数据源，请仅访问已获授权的内容，并遵守所在地法律法规及版权要求。

收藏、观看进度、设置和缓存保存在本机。应用不含广告或统计分析，不提供账号、云同步、视频下载或导出功能。可在「设置 → 存储与缓存」清理缓存。

## 许可证

[MIT License](https://github.com/UntR/Medeo/blob/main/LICENSE)
