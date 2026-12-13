# 变更记录

## 未发布 · Pre-alpha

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
