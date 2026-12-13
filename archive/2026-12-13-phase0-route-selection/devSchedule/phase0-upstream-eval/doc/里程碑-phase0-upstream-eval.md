# 上游构建与路线评估 — 里程碑

完成本工作区后，SuKey 将拿齐候选上游在离线构建、合并清单权限、词频学习落盘隔离、九键消歧和前端改造面上的实测证据，明确 Phase 1 采用的技术路线、输入引擎及首批随包数据包，并以正式选型 ADR 解锁 Android MVP 工程创建。

**当前进度：第一至第三阶段的发行包合并清单、离线资产、学习落盘源码与前端耦合盘点已完成，第四阶段选型提案 [ADR 0003](../../../../../docs/decisions/0003-android-route-and-engine.md) 已起草（状态为“提议”），当前等待维护者审阅确认路线决议。** 同设备真机触击数与延迟 P95 测量（`UE-04`）诚实保留为待补齐 NDK/CMake 或在 Phase 1 MVP 原型上对照执行。背景与设计依据见 [概述](概述.md)。

## 共用约束、文档出口与验证约定

- **仓库隔离**：本轮在系统临时目录检出的全部上游源码与四款官方发行包已在核查完成后彻底清理，本仓库无任何第三方源码或二进制残留。
- **正式文档归属**：实测结论已同步至 [上游调研](../../../../../docs/research/upstream-evaluation.md)，选型提案已写入 [0003-android-route-and-engine.md](../../../../../docs/decisions/0003-android-route-and-engine.md) 并登记于 [ADR 索引](../../../../../docs/decisions/README.md)，同时同步更新 [产品路线图](../../../../../docs/product/roadmap.md) 与离线手册进度页 [progress.html](../../../../../docs/visual/arch/progress.html)。
- **验收与公开审计**：具体测试场景、合成样本 `CS-01` 至 `CS-06` 及已执行结果见 [harness.md](harness.md)。

## 第一阶段：固定候选版本并复现仓库外构建

结果摘要：已锁定六款上游提交哈希与四款官方发行包 SHA-256，实测盘点本地环境（具备 OpenJDK `21.0.7` 与 Android SDK 34 `aapt2`/`adb`/模拟器，缺 SDK 36、NDK 28/30 与宿主 CMake/Ninja），复现证实了 `Trime` 在 Windows 下跨子模块相对符号链接悬空与强制宿主 CMake 编译 OpenCC 词典的构建门槛，并将全部子模块与 `libime` 外部下载清单移交 [词库与授权合规核查](../../phase0-data-licensing/doc/里程碑-phase0-data-licensing.md) 完成核验。详录见 [2026-12-13 核查实录](历史/2026-12-13-上游发行包清单与源码硬边界核查实录.md)，对应 [harness.md](harness.md) `UE-01`。本阶段**已完成构建条件与产物留证**（不在未获确认前向本机全局 SDK 安装数 GB 的 NDK/CMake）。

## 第二阶段：核查离线首启、权限备份与学习隔离硬边界

结果摘要：通过 `aapt2` 检查合并清单与 C++/Kotlin 调用链，检出三项决定选型走向的关键事实——① `Trime v3.3.13` 合并清单由 WorkManager 等依赖注入了 `WAKE_LOCK`、`ACCESS_NETWORK_STATE` 与 `FOREGROUND_SERVICE`，且全仓 259 个 Kotlin 文件零 `IME_FLAG_NO_PERSONALIZED_LEARNING` / `private_mode` 处理；② 四款应用均设 `allowBackup="true"`，其中 `Fcitx5 Android 0.1.3` 的 `data_extraction_rules.xml` 仅排除了静态 `files/usr`，未排除个人词典与输入历史；③ `librime` 与 `libime` 在无痕场景下均存在“仅阻断写入、未默认隔离已加载用户词库读取”且学习调用早于 `InputConnection.commitText` 确认的缺口，必须由 SuKey 自研会话层以“双会话/无用户库隔离 + 上屏成功后再确认/失败即回滚”兜底。详录见 [2026-12-13 核查实录](历史/2026-12-13-上游发行包清单与源码硬边界核查实录.md)，对应 [harness.md](harness.md) `UE-02` 与 `UE-03`。本阶段**已完成**。

## 第三阶段：执行合成语料同场景对照与前端耦合评估

结果摘要：已完成 `UE-05` 前端复用边界盘点与包内方案能力核对——证实 `Trime`（259 个 `.kt` 文件强耦合 YAML 主题引擎）、`Fcitx5 Android`（319 个 `.kt` 文件 + 19 个子模块，且全仓与 `libime` 均无原生 `2–9` 中文九键拼音实现）和 `Xime`（单服务类达 195 KB）若按重度路线 B 裁剪改造会扩散至绝大部分 UI 与生命周期，触发向**路线 C（成熟引擎薄 JNI 桥接 + 自研轻量 Android 前端）**切换的条件；同时确认 `librime` 原生 `speller/algebra` 可直接驱动九键数字映射并与 `rime-pinyin-simp` 共享词表。详录见 [2026-12-13 核查实录](历史/2026-12-13-上游发行包清单与源码硬边界核查实录.md)。注：`UE-04` 真机触击次数与延迟 P95 实测暂未在物理设备执行，留待 Phase 1 首版原型在同一合成样本 `CS-01` 至 `CS-06` 上与上游发行包同机对照。本阶段**核心耦合评估已完成，真机量化基线待 Phase 1 同机补测**。

## 第四阶段：汇合授权结论并落成技术路线选型 ADR

当前正在推进：已结合 `phase0-data-licensing` 的两层授权结论更新 [上游调研](../../../../../docs/research/upstream-evaluation.md)、[产品路线图](../../../../../docs/product/roadmap.md) 与 [progress.html](../../../../../docs/visual/arch/progress.html)，并起草 [ADR 0003](../../../../../docs/decisions/0003-android-route-and-engine.md)（状态：`提议`），推荐采用 **方案 C1（自研 Android 前端 + 薄桥接接入 `librime` + 构建期预编译 `rime-pinyin-simp` 全拼与九键代数方案）**，同时保留 **方案 C2（直连 `libime` 核心库 + 自研九键音节图构建器）** 作为对照选项。

下一步与完成条件：`UE-06` 静态审计已运行通过；**等待维护者确认选型提案 ADR 0003**（确认采用 C1 或 C2，以及是否允许为后续本地编译安装 Android NDK 与 CMake）。维护者确认后将 ADR 0003 状态改为“已接受”，归档两个 Phase 0 工作区并展开 Phase 1 实施工作区。本阶段**当前推进（待维护者拍板）**。

---

## 维护信息

- 工作区类型：常规实施工作区（技术选型与原型验证）
- 所属规划索引：[devSchedule/README.md](../../../../../devSchedule/README.md)
- 最近更新：2026-12-13（完成 UE-01/02/03/05/06 核查，提交 ADR 0003 提议待确认）
- 正式文档出口：[upstream-evaluation.md](../../../../../docs/research/upstream-evaluation.md)、[0003-android-route-and-engine.md](../../../../../docs/decisions/0003-android-route-and-engine.md)、[decisions/README.md](../../../../../docs/decisions/README.md)、[roadmap.md](../../../../../docs/product/roadmap.md)、[progress.html](../../../../../docs/visual/arch/progress.html)
