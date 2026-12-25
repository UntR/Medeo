<p align="center">
  <img src="docs/medeo-logo-preview.svg" width="88" alt="Medeo" />
</p>
<h1 align="center">Medeo</h1>
<p align="center"><strong>You can’t make me pay for VIP, then VVIP, then VVVIP.</strong></p>
<p align="center">A free, open-source video player for Android. Search across sources, switch streams without losing your place, and keep favorites and progress on your device.</p>
<p align="center">
  <a href="https://github.com/UntR/Medeo/releases/latest"><strong>Download APK</strong></a> ·
  <a href="#screenshots">Screenshots</a> ·
  <a href="#roadmap">Roadmap</a> ·
  <a href="#feedback">Feedback</a> ·
  <a href="README.md">简体中文</a>
</p>

> [!IMPORTANT]
> **Medeo is completely free. If someone charged you for this app, you were scammed.**
>
> Download the official APK from [GitHub Releases](https://github.com/UntR/Medeo/releases/latest). No account, paid membership, or activation fee is required.

## Screenshots

| Discover | Seek and select episodes | Settings |
| :---: | :---: | :---: |
| ![Trending shows and category filters](docs/screenshots/home.png) | ![Seek preview and episode list](docs/screenshots/seek.png) | ![Source management, appearance, and free app notice](docs/screenshots/settings.png) |

**Landscape playback in dark mode** — Open the panel on the right to adjust speed, switch streams, or set a sleep timer.

![Landscape player with the playback tools open](docs/screenshots/player-landscape.png)

## Features

- **Discover** trending movies and shows, filter by category, or search enabled sources together. Results from other sources remain available if one fails.
- **Resume across streams.** If playback fails, Medeo tries to match the episode on another stream and resume at your last position. You can choose manually when the match is uncertain.
- **Watch a series.** Set intro and outro skips per title. Cancel autoplay during the five-second countdown, or stop after a time interval or a set number of episodes.
- **Adjust playback speed.** Tap the speed button, then slide up or down on the right side of the video. In portrait, press and hold to speed up (2× by default). Slide down and release to lock that speed. Hold again, slide to the top of the video, and release to return to 1×.
- **Control playback.** Choose speeds from 0.5× to 3×, use picture-in-picture, adjust subtitles and audio sync, and bookmark scenes. Seek previews use cached video when available.
- **Monitor playback.** Check resolution, frame rate, network speed, and stalls. Compare streams using playback history on your device.

## Installation and updates

1. On Android 7.0 or later, open the [latest release](https://github.com/UntR/Medeo/releases/latest) and download the file ending in `.apk` under **Assets**.
2. Open the APK and follow the installation prompts. You can install updates over an official build with the same signing certificate.
3. Read the notice on first launch. Under **设置 → 规则管理**, enable sources you are authorized to use. See the [source rules guide](https://github.com/UntR/Medeo/blob/main/docs/rules/README.md).

Check for updates under **设置 → 关于软件与更新** or read the [v0.2.6.1 release notes](https://github.com/UntR/Medeo/releases/tag/v0.2.6.1).

## Roadmap

**Working hard to beat procrastination.**

**Super-resolution and frame interpolation are not included in v0.2.6.1.** Target versions are tentative and depend on device testing.

| Target | Feature | Evaluation plan |
| --- | --- | --- |
| v0.2.7 | Super-resolution and image quality | Start with lightweight sharpening, then evaluate upscaling, animation line enhancement, and debanding. Compare identical frames for subtitle edges, noise, and shadow detail. |
| v0.2.8 | Experimental frame interpolation | Test 24→48, 25→50, and 30→60 fps. Keep it off by default and disable it at other playback speeds. Check fast movement and cuts for ghosting, distortion, and sync issues. |

We plan to measure battery drain, temperature, and dropped frames during extended playback, with an option to keep the original image and automatic fallback when performance drops.

## Feedback

Suggestions, usability feedback, and bug reports are welcome.

- [Open a GitHub issue](https://github.com/UntR/Medeo/issues/new) · [Browse existing issues](https://github.com/UntR/Medeo/issues)
- Email [nnericzhang@gmail.com](mailto:nnericzhang@gmail.com)

For bug reports, please include your device model, Android and Medeo versions, steps to reproduce, and what happened. Remove personal information, private endpoints, and access tokens from screenshots and logs.

## Content and privacy

Medeo does not provide or host video content. Search results and playback URLs come from sources you enable. Only access content you are authorized to use and follow applicable laws and copyright requirements.

Favorites, progress, settings, and caches stay on your device. Medeo has no ads, analytics, accounts, cloud sync, video downloads, or video export. Clear the cache under **设置 → 存储与缓存**.

## License

[MIT License](https://github.com/UntR/Medeo/blob/main/LICENSE)
