# 变更记录

## 未发布 · Pre-alpha

### 2026-12-19

- 密码框中的退格、光标跳转与清空操作交由编辑器处理，避免读取输入内容。密码框停用按键预览，切换输入框时清除旧气泡。
- 仅在允许学习且上屏成功后更新最近表情。密码框、禁止学习和关闭学习时展示默认表情。补充 OpenCC 三份随包词典的[来源与校验值](THIRD_PARTY_NOTICES.md)。

### 2026-12-14

- 完成 `phase1-keyboard-and-session` 与 `phase1-privacy-and-settings` 第一阶段落地：在薄 JNI 扩展单条个人词删除与构建期预编译 OpenCC `s2t` 词组级简繁词典（通过 `CS-01`/`02`/`06` 与 `KS-01` 原生 JUnit 回归）；在 `org.sukey.ime.keyboard` 实现雾白/石墨双主题 26 键（三排上滑输数符、双标点夹空格）与九键（左栏选音）、多行候选展开、长按候选悬浮菜单（单条删本地词/置顶）、`123` 数字层、9 类特殊符号与 7 类 Emoji 中心（无颜文字，带选完回键盘/锁定面板开关）、单手模式、`I 光标` 编辑面板及防遗留定时器退格保护；在 `org.sukey.ime.settings` 实现零账号三步启用向导、短缓冲 PCM 按键音效与零权限系统触感振动、学习开关、一键彻底清除（物理删除 `userdb` 与最近表情）及离线开源声明页。Debug 与 Release（双架构 `11.11 MiB`）APK 经 `aapt2` 校验均保持 `0` 项权限申请与 `allowBackup="false"`。
- 记录 [ADR 0004 神经网络轨迹手写输入演进提案](docs/decisions/0004-neural-handwriting-route.md)（Phase 1 暂缓手写，Phase 2 评估用户自托管无状态轨迹推理过渡并最终收敛至 `3–10 MB` 端侧纯离线部署，默认离线版保持零 `INTERNET` 权限），同步更新 [产品路线图](docs/product/roadmap.md)、[隐私承诺](PRIVACY.md) 与 [离线架构手册](docs/visual/arch/progress.html)。
- 完成去商业化主流标杆本地交互原型定稿，并将 26 键上滑、长按候选单条删本地词、OpenCC 词组级简繁切换、9 类特殊符号与 Emoji 中心、按键音效与振动等规格同步写入 [实施规划工作区索引](devSchedule/README.md) 的 Phase 1 工作区。

### 2026-12-13

- 建立中英文项目入口、产品范围、分阶段验收计划和协作流程。
- 确定 SuKey 自有代码使用 GPL-3.0-only，建立第三方代码与资产审核清单。
- 初查六个上游项目，比较三种复用路线。引擎与 Android 前端选型待确认。
- 增加可离线浏览的架构手册，说明拟议输入流程、数据边界和目录归属。暂无可安装版本。
- 记录[自托管联想提案](docs/decisions/0002-self-hosted-prediction.md)，待评估本机资源成本与实际收益。默认离线要求不变。
- 增加公开前的人工审查清单、本地提交与推送钩子、合成数据回归测试和只读 CI。启用 GitHub 私密漏洞报告。
- 建立 [实施规划工作区索引](devSchedule/README.md) 及 `phase0-upstream-eval`、`phase0-data-licensing` 两个 Phase 0 工作区，固化首批合成测试样本 `CS-01` 至 `CS-06`。
- 完成候选官方发行包合并清单、云备份排除项、学习落盘隔离源码与词库两层授权深验，更新 [上游调研](docs/research/upstream-evaluation.md) 并提交 [ADR 0003 技术路线与引擎选型提案](docs/decisions/0003-android-route-and-engine.md)（待维护者确认）。
- 确认 [ADR 0003](docs/decisions/0003-android-route-and-engine.md) 为“已接受”，将 Phase 0 工作区归档至 [2026-12-13 快照](archive/2026-12-13-phase0-route-selection/README.md)，并在 [实施规划工作区索引](devSchedule/README.md) 建立 Phase 1 三个实施工作区。
- 落地 `org.sukey.ime` 单模块五职责包最小 Android 骨架、`librime` 薄 JNI 双态会话隔离与构建期预编译简化字全拼/九键词典，补齐 [第三方声明](THIRD_PARTY_NOTICES.md) 与 `licenses/` 许可证原文；产出首个离线可安装骨架 APK，通过 `aapt2` 零网络权限与 `allowBackup="false"` 校验及 `CS-01`、`CS-02`、`CS-06` 引擎/会话自动化测试。
