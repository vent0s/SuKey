# SuKey · 素键输入法

**Just type. Nothing more.**

[English](README.md) · [产品路线图](docs/product/roadmap.md) · [离线架构手册](docs/visual/architecture.html) · [上游调研](docs/research/upstream-evaluation.md)

素键是一款以隐私为先、面向普通用户的开源中文输入法。我们希望在离线状态下，也能有主流中文键盘的整句输入质量、词汇覆盖和操作效率。

**Pre-alpha，优先开发 Android。** 已按 [ADR 0003](docs/decisions/0003-android-route-and-engine.md) 落地自研轻量 Android 前端、薄 JNI 桥接 `librime`、构建期预编译简化字拼音与 OpenCC `s2t` 简繁词典：包含雾白/石墨双主题 26 键与九键触控键盘、长按单条删本地词、符号与 Emoji 中心、零账号三步启用向导及一键清除个人数据设置页，合并清单保持零权限申请；真机飞行模式全量冒烟与面向用户的正式签名发行包仍在推进中。其他平台留待 Android 版本成熟后评估。

## 希望你用起来是什么感觉

选好全键盘或九宫格，打一句话，改错一个音节，继续往下写。第一次使用时，不需要先弄懂输入方案、编译词库或修改配置。

- **先把字打好。** 首屏能找到想要的词，整句少返工，切到英文、数字和符号时不丢内容。
- **离线也能用。** 目标是 Android 默认不申请互联网权限，输入无需账号或服务器。学习词频只在本机进行，可关闭、可清除。
- **让有用的工具留在手边。** 快捷短语、表情、剪贴板和外观设置可以服务输入。官方版本不放广告、信息流和追踪组件。

## 从哪里开始看

下载仓库后，用浏览器直接打开 [架构手册](docs/visual/architecture.html)。跟着 `nihao` 走一遍选词上屏，再切换输入场景，看什么时候可以学习“你好”。整个演示可断网使用，无需启动服务。

| 想了解的问题 | 从这里开始 |
| --- | --- |
| 第一版要好用到什么程度？ | [愿景](docs/product/vision.md) · [验收场景](docs/product/requirements.md) · [路线图](docs/product/roadmap.md) |
| 代码、键盘布局和词库分别放哪？ | [架构与目录规划](docs/architecture/overview.md) · [决策记录](docs/decisions/README.md) |
| 有哪些成熟项目可以复用？ | [六个上游项目与三条路线](docs/research/upstream-evaluation.md) |
| 怎么保护输入内容？ | [隐私承诺](PRIVACY.md) · [安全报告](SECURITY.md) |

## 一起开发

当前正在推进 Android 首版（Phase 1）的双布局触控键盘与离线隐私回归。欢迎补充可复现的离线测试、用虚构文本写成的九键用例，以及能追溯来源的词库授权信息。参与前请看 [贡献指南](CONTRIBUTING.md) 和 [变更记录](CHANGELOG.md)。请勿分享真实输入历史。

## 开源许可

SuKey 自有代码采用 [GNU 通用公共许可证第 3 版](LICENSE)（仅第 3 版，`GPL-3.0-only`），不提供担保。第三方代码与资产分别遵循原授权，详见 [第三方声明](THIRD_PARTY_NOTICES.md) 和 [许可管理](docs/legal/licensing.md)。
