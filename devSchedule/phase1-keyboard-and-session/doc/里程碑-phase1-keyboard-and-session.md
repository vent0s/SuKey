# 双布局键盘与连续输入交互 — 里程碑

完成本工作区后，用户将能在 Android 系统启用素键后看到完整可触控的 26 键全拼、九键拼音及英文/数字/符号键盘，无需修改任何配置即可在手机屏幕上完成选词、九键音节重选、整句与错拼修改及中英混段输入（跑通 [验收场景 A02–A05](../../../docs/product/requirements.md)）。

当前状态：**待启动**（前置依赖 [phase1-engine-skeleton](../../phase1-engine-skeleton/doc/里程碑-phase1-engine-skeleton.md) 完成最小 Android 骨架、`librime` 预编译词表打包与会话状态机打通；本轮按停止边界暂不展开本工作区实现）。本计划职责聚焦视图与编辑交互，采用轻量两阶段结构。

## 第一阶段：26 键、九键与候选/音节筛选栏视图落地

在 `keyboard` 与 `assets/layouts/` 下实现可读的 26 键全拼、九键拼音、英文及数字符号键位定义与轻量绘制视图，连接 `session` 层的候选快照与九键音节筛选/锁定接口，支持长按与退格重复。

完成条件：界面不直接持有 `InputConnection` 或引擎句柄；`CS-01` 至 `CS-04` 可通过真实触控事件驱动完成选词、九键局部重选与错拼保留（对应 A02–A04）。本阶段待启动。

## 第二阶段：中英数字符号切换与跨输入框焦点生命周期回归

打通中文、英文、数字及符号层之间的清晰切换与一键返回路径，并在 `ime` 层完善光标移动、焦点切换和异常断连时的组合串清理。

完成条件：跑通 `CS-05` 与 [requirements.md](../../../docs/product/requirements.md) 中的 A05、A06（无丢字、重复提交或意外空格，切换输入框或切入密码框时旧候选立即失效）。本阶段待启动。

---

## 维护信息

- 工作区类型：轻量实施工作区（键盘视图与连续输入交互）
- 所属规划索引：[devSchedule/README.md](../../README.md)
- 最近更新：2026-12-13
- 正式文档出口：[overview.md](../../../docs/architecture/overview.md)、[requirements.md](../../../docs/product/requirements.md)、[architecture.html](../../../docs/visual/architecture.html)
