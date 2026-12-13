# 隐私设置、数据清除与真机冒烟 — 里程碑

完成本工作区后，素键将具备完整的新手启用引导、默认布局选择、本地词频学习开关、一键彻底清除个人词库以及应用内离线开源许可展示页，并在飞行模式干净测试设备上完整通过 [Android 首版验收场景 A01–A09](../../../docs/product/requirements.md)。

当前状态：**待启动**（前置依赖 [phase1-engine-skeleton](../../phase1-engine-skeleton/doc/里程碑-phase1-engine-skeleton.md) 与 [phase1-keyboard-and-session](../../phase1-keyboard-and-session/doc/里程碑-phase1-keyboard-and-session.md) 完成；本轮按停止边界暂不展开本工作区实现）。本计划聚焦设置页与首版端到端冒烟，采用轻量两阶段结构。

## 第一阶段：启用向导、隐私开关清除入口与离线开源声明页

在 `settings` 包实现无需联网与账号的系统输入法启用引导、26 键/九键默认布局切换、本地词频学习开关、彻底清除入口（连同 `librime` 用户词典目录一并物理删除并重建干净会话），以及可直接离线阅读 `GPL-3.0-only`、`librime` 与 `rime-pinyin-simp` 全文声明的许可页。

完成条件：关闭学习后立即切入纯净无用户库会话，执行清除并重启后词序完全恢复初始基线（对应 A01、A07），应用内许可展示与 [第三方声明](../../../THIRD_PARTY_NOTICES.md) 一致。本阶段待启动。

## 第二阶段：发布变体复核与飞行模式干净设备 A01–A09 全量冒烟

构建 Release 变体并复核混淆/资源压缩后的合并清单、签名后包体与备份规则，在全程断网的干净测试设备上按 A01–A09 逐项实测并记录脱敏基准结论（版本、设备、词表哈希、首屏命中与触击数）。

完成条件：A01–A09 全部通过并将脱敏实测摘要回写至正式验收文档与离线架构手册进度页，完成 Phase 1 收官。本阶段待启动。

---

## 维护信息

- 工作区类型：轻量实施工作区（偏好管理、合规展示与首版端到端验收）
- 所属规划索引：[devSchedule/README.md](../../README.md)
- 最近更新：2026-12-13
- 正式文档出口：[PRIVACY.md](../../../PRIVACY.md)、[THIRD_PARTY_NOTICES.md](../../../THIRD_PARTY_NOTICES.md)、[requirements.md](../../../docs/product/requirements.md)、[progress.html](../../../docs/visual/arch/progress.html)
