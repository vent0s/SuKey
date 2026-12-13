# 上游构建与路线评估 — 验证办法

## 测试准备与共同约束

所有源码检出与发行包核验均在仓库外系统临时目录完成，交付前清理干净；真机或模拟器实测严禁在含有个人常用词库、真实聊天记录或私人剪贴板的环境中运行。向仓库回写时，所有路径均采用相对仓库根路径或 Android API 抽象目录名（如 `Context.filesDir`），不写入宿主机或设备系统的本机路径字面量。

### 首批合成测试样本集（CS-01 至 CS-06）

下列纯虚构样本对应 [首版验收场景 A02–A08](../../../../../docs/product/requirements.md)，供上游对照和后续 Phase 1 回归共用：

| 样本编号 | 布局与按键序列 | 期望候选与重点观察项 | 关联场景 |
| --- | --- | --- | --- |
| `CS-01` | 26 键输入 `nihao`；九键输入 `64426`；选定后执行一次退格 | 首屏能选出“你好”，目标输入框仅收到一次提交，无残留拼写串，退格行为符合直觉 | A02、A03 |
| `CS-02` | 九键输入 `64`（观察 `ni` 与 `mi`），再输入 `9464`（观察 `xing` 与 `ying`），锁定首音节后回删改选次音节 | 无需切换到 26 键即可重选音节、回删上一段；记录从按键到选准目标词的总触击数 | A03 |
| `CS-03` | 26 键与九键分别输入 `jintiantianqihenhao`、`womenmingtiankaishiceshi` | 观察整句首选或首屏是否给出“今天天气很好”“我们明天开始测试”，记录额外选词与回删次数 | A04 |
| `CS-04` | 26 键输入邻键错拼 `nihai` | 观察候选栏能否同时覆盖纠错目标“你好”与合法原拼“你还”；手动点选“你还”时不得被静默替换 | A04 |
| `CS-05` | 连续分段输入中文“会议”、英文 `Room`、数字 `203` 和符号 `!` | 中英、数字、符号切换与返回路径清楚，最终文本无丢字、重复上屏或强制插入的多余空格 | A05 |
| `CS-06` | 普通框与禁止学习框分别重复输入低频合成串 `sujianceshi` 并逐字选成“素键测试”三次 | 普通框开启学习时可观察到词频提升并在清除后恢复干净基线；禁止学习框与密码框全程零新增记录 | A06–A08 |

## 测试场景与执行状态

### UE-01：仓库外固定版本构建条件与产物留证（已完成工具链与官方包留证 · 2026-12-13）

已检出锁定提交的 `Trime` (`726dbd069448fca0f05fa4c5a8753104f0f61c97`) 与 `Fcitx5 Android` (`0f4ef1d597e399f72e6e1e7a684e990259eded60`)，登记全部子模块 40 位提交哈希与 `libime` 构建外部拉取归档的 SHA-256，并对四款官方发行包计算 SHA-256 留证（详见 [2026-12-13 核查实录](历史/2026-12-13-上游发行包清单与源码硬边界核查实录.md)）。

本地工具链实测发现宿主具备 OpenJDK `21.0.7` 与 Android SDK 34（`aapt2`、`adb`、模拟器），缺少上游原生编译所需的 SDK 36、NDK（`28.0.13004108` / `30.0.16248370`）及宿主 CMake/Ninja，且在 Windows 下实测复现了 `Trime` 跨子模块相对符号链接悬空问题。在维护者确认引入 NDK/CMake 前未改动本机全局 SDK。

### UE-02：合并清单、备份与首启离线资产检查（已通过二进制与源码核验 · 2026-12-13）

使用 Android SDK `build-tools/34.0.0/aapt2` 对四款官方发行包执行 `aapt2 dump permissions`、`aapt2 dump xmltree --file AndroidManifest.xml` 并遍历 `assets/` 与 `lib/`：

- 查明 `Trime v3.3.13` 合并清单因依赖库引入了源码主清单未见的 `WAKE_LOCK`、`ACCESS_NETWORK_STATE`、`FOREGROUND_SERVICE`；`Fcitx5 Android 0.1.3` 合并清单仅含 `VIBRATE`、`POST_NOTIFICATIONS` 与签名级 `IPC`/`PLUGIN` 权限。
- 查明四款发行包均为 `allowBackup="true"`，且 `Fcitx5 Android` 的 `data_extraction_rules.xml` 仅排除了只读 `files/usr`，未排除个人词典与输入历史，明确了 SuKey 必须采用 `android:allowBackup="false"` 的设计约束。
- 查明 `Trime` 与 `Fcitx5 Android` 官方默认安装包内均**未内置开箱即用的中文九键方案**，且 `Trime` 内置未编译 `.dict.yaml` 需首启部署编译，明确了 SuKey 必须在构建期预编译全拼与九键二进制词典随 `assets/` 分发。

### UE-03：学习落盘时机与敏感场景零写入检查（已完成源码调用链核验 · 2026-12-13）

逐行核查 `librime`（`memory.cc`、`script_translator.cc`）、`Trime`（`Rime.kt`、`rime_jni.cc`）、`Fcitx5 Android`（`CapabilityFlag.kt`、`FcitxInputMethodService.kt`）与 `fcitx5-chinese-addons`（`pinyin.cpp`）及 `libime`（`pinyincontext.h`）：

- 证实 `Trime` 全仓未读取 `IME_FLAG_NO_PERSONALIZED_LEARNING`，未调用 `librime` 的 `private_mode`。
- 证实 `librime`（开启 `private_mode` 时）与 `fcitx5-chinese-addons`（处于 `CapabilityFlag::Sensitive` 时）均只阻断了个人词频**写入**，查询候选时仍会**读取**已挂载的内存/磁盘用户词库；且两套实现的学习触发均位于 `InputConnection.commitText` 成功确认之前。
- 由此锁定 SuKey Phase 1 的强制验收架构：敏感/禁止学习框必须路由至不挂载用户词库的纯净系统词典会话（既不写也不读）；普通框必须在 `InputConnection.commitText` 返回成功后再提交学习（在 `librime` 中于连接失效时调用 `RevertRecentTransaction` 回滚，在 `libime` 中于 `commitText` 成功后才调用 `context.learn()`）。真机文件时间戳与存储快照回归留待 Phase 1 SuKey 原型包通过 `adb` 实测验证。

### UE-04：合成样本与 A01–A09 同设备对照（计划中 · 待 Phase 1 原型同机执行）

本轮未启动模拟器或连接物理测试机运行触击计数与候选延迟 P95 测量。`CS-01` 至 `CS-06` 样本集已固化，待选型 ADR 确认并在 Phase 1 产出最小可安装 APK 后，在同一干净测试环境对 SuKey MVP 与上游参照包同步执行分项计分。

### UE-05：前端复用边界与维护面盘点（已通过 · 2026-12-13）

统计并审阅主测前端代码规模与耦合方向（`Trime` 259 个 Kotlin 文件深绑 YAML 主题序列化，`Fcitx5 Android` 319 个 Kotlin 文件深绑插件/IPC 且无九键实现，`Xime` 单服务文件达 195 KB），确认重度复用现有前端的裁剪面已覆盖绝大部分 UI、设置与生命周期，触发转向路线 C（自研轻量 Android 前端 + 薄 JNI 引擎桥接）的预设条件。

### UE-06：选型文档闭环与仓库静态审计（已运行验证 · 2026-12-13）

临时目录清理与正式文档同步完成后，在仓库根目录运行：

```sh
node tools/audit.mjs worktree
node tools/check-docs.mjs
node .agents/skills/visual-arch-docs/scripts/verify_static_docs.mjs docs/visual
git diff --check
```

全部零报错通过。

## 自动化进展

- **已运行自动化**：`UE-06` 中的公开仓库隐私审计、全仓 Markdown 相对链接及 `LICENSE` 校验、离线可视化手册静态校验与 Git 格式检查均已执行通过。
- **计划中的自动化**：Phase 1 建立 Android 工程后，将：① 在构建校验中加入 `aapt2 dump permissions` 合并清单零网络权限与 `allowBackup="false"` 断言；② 将 `CS-01` 至 `CS-06` 及“无痕框零读零写 + `commitText` 失败不落盘”转化为 `test/` 与 `androidTest/` 自动化回归测试。
