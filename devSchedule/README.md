# SuKey 实施规划工作区索引

本目录按阶段滚动维护当前活跃的实施规划与验证办法。项目的产品范围、架构职责与长期决议以 [产品路线图](../docs/product/roadmap.md)、[架构说明](../docs/architecture/overview.md) 和 [决策记录](../docs/decisions/README.md) 为权威出口；每个工作区的唯一实时进度入口是各自的 `里程碑-{工作区名}.md`。

当前处于 **Phase 1（Android MVP）**。依据已接受的 [ADR 0003](../docs/decisions/0003-android-route-and-engine.md)，Phase 1 按职责与交付节奏划分为三个工作区：先在 `phase1-engine-skeleton` 打通最小工程骨架、构建期预编译词表与 `librime` 双态会话隔离首包，随后在后续轮次依次推进触控双布局键盘与隐私设置回归。

## 当前活跃工作区（Phase 1）

| 工作区 | 类型与当前状态 | 唯一进度入口与配套说明 | 负责解决的事项 | 正式文档出口 |
| --- | --- | --- | --- | --- |
| `phase1-engine-skeleton`<br>工程骨架与 librime 离线首包 | 常规 · 已完成 | [里程碑](phase1-engine-skeleton/doc/里程碑-phase1-engine-skeleton.md) · [概述](phase1-engine-skeleton/doc/概述.md) · [验证办法](phase1-engine-skeleton/doc/harness.md) | 按许可规范引入锁定版 `librime` 与 `rime-pinyin-simp`，建立单一模块五职责包最小 Android 骨架与薄 JNI 桥接，构建期预编译全拼/九键词典打入 `assets/`，实现普通会话与无用户库纯净会话隔离，产出首包 APK 并跑通 `aapt2` 与 `CS-01`/`CS-02`/`CS-06` 自动化测试 | [第三方声明](../THIRD_PARTY_NOTICES.md)、[架构说明](../docs/architecture/overview.md)、[离线架构手册](../docs/visual/architecture.html)、[产品路线图](../docs/product/roadmap.md) |
| `phase1-keyboard-and-session`<br>双布局键盘、简繁与标杆交互 | 常规 · 已完成（代码与自动化已就绪，待真机触控复核） | [里程碑](phase1-keyboard-and-session/doc/里程碑-phase1-keyboard-and-session.md) · [验证办法](phase1-keyboard-and-session/doc/harness.md) | 按已定稿去商业化主流标杆原型落地 26 键（上滑数符、双标点夹空格）与九键（左栏音节筛选）、OpenCC 词组级简繁切换、候选长按悬浮菜单单条删本地词、9 类符号/特殊符号与 Emoji 面板（不含颜文字）、纯净快捷面板/光标编辑及雾白/石墨双主题，跑通 `KS-01` 原生回归并合入可安装 APK（真机触控同 [A02–A06](../docs/product/requirements.md) 一并复核） | [架构说明](../docs/architecture/overview.md)、[验收场景](../docs/product/requirements.md)、[离线架构手册](../docs/visual/architecture.html) |
| `phase1-privacy-and-settings`<br>手感偏好、隐私设置与真机冒烟 | 轻量 · 第一阶段已完成（待飞行模式真机 A01–A09 冒烟） | [里程碑](phase1-privacy-and-settings/doc/里程碑-phase1-privacy-and-settings.md) | 已完成零账号离线三步启用向导、默认布局/简繁/深浅主题、多档短缓冲按键音效与无权限系统触感振动设置、学习开关、一键彻底清除（物理删除 `userdb` 与最近表情）及离线开源声明页，并完成 Debug/Release 双包 `aapt2` 零权限审计；剩余在飞行模式干净设备上回归 [A01–A09](../docs/product/requirements.md) | [隐私承诺](../PRIVACY.md)、[第三方声明](../THIRD_PARTY_NOTICES.md)、[验收场景](../docs/product/requirements.md) |

## 已归档历史工作区

- [2026-12-13 · Phase 0 技术选型与授权核查工作区](../archive/2026-12-13-phase0-route-selection/README.md)（含 `phase0-upstream-eval` 与 `phase0-data-licensing` 完整快照与 SHA-256 清单）
