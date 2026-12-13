# 工程骨架与 librime 离线首包 — 里程碑

完成本工作区后，SuKey 将拥有首个从纯源码与纯文本词表构建的可安装 Android 输入法骨架 APK：合并清单经 `aapt2` 验证零网络权限且 `android:allowBackup="false"`，包内内置构建期预编译好的全拼与九键二进制词典，且 `engine` 薄 JNI 桥接与 `session` 双态隔离状态机通过真实原生 `librime` 驱动的自动化测试（覆盖 `CS-01`、`CS-02`、`CS-06`）。

**当前进度：已完成全部三个阶段（`ES-01` 至 `ES-05` 校验通过），按阶段边界停止。** 本工作区严守当前阶段边界，已完成五个职责包（`ime`、`keyboard`、`session`、`engine`、`settings`）的最小工程骨架与核心引擎/会话闭环，暂不展开完整触控键盘 UI 与设置页（留交后续工作区）。背景与机制说明见 [概述](概述.md)。

## 共用约束、文档出口与验证约定

- **许可与代码规范**：所有新增自有源码文件头标注 `SPDX-License-Identifier: GPL-3.0-only`；不在仓库内建立跨目录相对符号链接，不向未忽略工作树写入任何二进制文件、本机路径或非公开邮箱。
- **正式文档归属**：第三方资产与依赖信息同步写入 [第三方声明](../../../THIRD_PARTY_NOTICES.md) 与 `licenses/`；工程结构与进度同步更新至 [产品路线图](../../../docs/product/roadmap.md)、[离线架构手册](../../../docs/visual/architecture.html) 及 [变更记录](../../../CHANGELOG.md)。
- **验证约定**：构建、清单审计与自动化测试场景 `ES-01` 至 `ES-05` 统一见 [harness.md](harness.md)。

## 第一阶段：锁定第三方词表、许可证与原生源码校验拉取

引入 `rime-pinyin-simp`（锁定提交 `0c6861ef7420ee780270ca6d993d18d4101049d0`）词表源文件至 `data/dictionaries/pinyin-simp/`，将 `librime`（`940d92c2ae9311928c9fcce9ea0e110f00ba2557`）及 `Boost`、`yaml-cpp`、`leveldb`、`marisa-trie`、`OpenCC` 的许可证全文存入 `licenses/`，同步更新 [第三方声明](../../../THIRD_PARTY_NOTICES.md)。配置纯文本 Gradle 启动脚本与带严格 SHA-256 校验的原生源码拉取/CMake 构建脚本（关闭引擎内部日志与时间戳）。

完成条件：通过 [harness.md](harness.md) 中的 `ES-01`；第三方许可证、校验值与声明文件齐全，工作树零二进制与隐私审计告警。本阶段**已完成**。

## 第二阶段：实现全拼/九键方案、构建期词典预编译与薄 JNI 双态会话

在 `android/app/src/main/assets/schemas/` 编写 SuKey 自有 `GPL-3.0-only` 全拼方案（`sukey_pinyin`）、九键代数方案（`sukey_t9_pinyin`，支持 `2–9` 数字拼写与多音节切分）及两者共享同一份编译词典的零用户库纯净伴生方案（`sukey_pinyin_clean`、`sukey_t9_pinyin_clean`）；编写宿主机 `sukey_dict_compiler` 在构建期生成 `.table.bin` / `.prism.bin` 打入 APK `assets/rime/`。同时按 [架构说明](../../../docs/architecture/overview.md) 建立 `org.sukey.ime` 下的 `engine`、`session`、`ime`、`keyboard`、`settings` 最小骨架，打通双态会话隔离、九键音节筛选锁定与 `commitText` 失败事务回滚。

完成条件：通过 [harness.md](harness.md) 中的 `ES-02` 与 `ES-03`；宿主机预编译工具产出共享 `pinyin_simp.table.bin`（`1,475,920` 字节）及全拼/九键棱镜，Android NDK `arm64-v8a` 与 `x86_64` 的 `libsukey_rime_jni.so` 均编译成功。本阶段**已完成**。

## 第三阶段：首包 APK 清单审计、核心用例自动化测试与文档同步

执行本地 Gradle 打包产出首个 Debug/Release APK，用 `aapt2` 验证最终合并清单与包内预编译离线词典；在本地自动化测试中加载真实原生 `librime` JNI 库跑通 `CS-01`、`CS-02`、`CS-06` 及密码/无痕/失败回滚断言；最后同步更新离线架构手册、`CHANGELOG.md` 并完成全仓静态审计。

完成条件：通过 [harness.md](harness.md) 中的 `ES-04` 与 `ES-05`；已产出 `app-debug.apk`（`27,270,921` 字节，SHA-256 `35a29ab4bfbe630a8e5805de59b8e12f528c9a993459bba1ab4620d1f0774eed`），`aapt2` 校验零请求权限且 `allowBackup=false`，`SuKeyEngineAndSessionTest` 三组真实原生测试全部零失败通过，达标后按熔断约定立即停止并汇报。本阶段**已完成**。

---

## 维护信息

- 工作区类型：常规实施工作区（Android 工程初始化与核心引擎接入）
- 所属规划索引：[devSchedule/README.md](../../README.md)
- 最近更新：2026-12-13
- 正式文档出口：[THIRD_PARTY_NOTICES.md](../../../THIRD_PARTY_NOTICES.md)、[overview.md](../../../docs/architecture/overview.md)、[roadmap.md](../../../docs/product/roadmap.md)、[architecture.html](../../../docs/visual/architecture.html)、[CHANGELOG.md](../../../CHANGELOG.md)
