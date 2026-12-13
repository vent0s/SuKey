# ADR 0003 · 采用自研 Android 前端与薄桥接接入 librime 及袖珍拼音基线

2026-12-13 · 已接受 · 维护者已确认采用方案 C1，解锁 Phase 1 Android 工程创建

## 问题与硬约束

在进入 Phase 1 创建 Android 工程前，需要同时确定三件事：Android 前端复用程度、中文转换引擎，以及首版随安装包离线分发的词表与输入方案。任一组合都必须同时满足 [A01–A09](../product/requirements.md)、[隐私承诺](../../PRIVACY.md) 与 [GPL-3.0-only 许可规则](../legal/licensing.md)：

- 合并后 `AndroidManifest.xml` 无联网与无关后台权限，个人学习数据默认排除在系统云备份与设备迁移之外。
- 断网首次启用无需手工部署配置，26 键全拼与九键拼音（`64426` → “你好”及 `64` 选音消歧）开箱可用。
- 收到 `IME_FLAG_NO_PERSONALIZED_LEARNING` 时既不更新也不读取个人词频；普通输入框仅在学习开启且 `InputConnection.commitText` 成功上屏后才保留词频更新。
- 随包代码、方案、词表与模型均须有可追溯两层以上的干净开源授权，不含商业专有词库或附加非商用限制（如 `CC BY-NC`）的衍生语料。

## 核查证据与候选比较

对锁定提交源码与四款官方发行包执行 `aapt2` 合并清单检查、调用链追踪与词表溯源（详见 [上游调研](../research/upstream-evaluation.md)）后，关键事实如下：

1. **分叉或重度复用现有前端（路线 A 与重度路线 B）均不成立**：
   - `Xime v3.6.0` 合并清单含 `INTERNET`、`RECORD_AUDIO` 等权限，单服务类 `XimeInputMethodService.kt` 达 195 KB，源码缺文件级 `-or-later` 标识且含无源码模型权重，不能复用代码与资产。
   - `Trime` (`726dbd0` / `v3.3.13`) 含 259 个 Kotlin 文件，界面与 `trime.yaml` 主题序列化紧耦合；合并清单由依赖库注入了 `WAKE_LOCK`、`ACCESS_NETWORK_STATE`、`FOREGROUND_SERVICE`；全仓未处理 `IME_FLAG_NO_PERSONALIZED_LEARNING`，未配置备份排除规则，默认包无九键方案且首启需在端侧编译词表。
   - `Fcitx5 Android` (`0f4ef1d` / `0.1.3`) 含 319 个 Kotlin 文件与 19 个子模块（含 Nix 预编译二进制库），围绕守护进程、跨应用插件与 IPC 构建；其 `data_extraction_rules.xml` 仅排除了只读静态目录 `files/usr`，未排除个人词典与历史；且全仓与底层 `libime` 均无中文九键拼音实现。
2. **候选引擎与数据组合对比（路线 C：成熟引擎薄 JNI 桥接 + 自研轻量 Android 前端）**：

| 选项 | 核心组成 | 主要优势 | 主要代价与必须补齐的边界 |
| --- | --- | --- | --- |
| **C1（推荐）** | 自研 Android 前端 + 薄 JNI 接入 `librime` (`BSD-3-Clause`) + 构建期预编译 `rime-pinyin-simp` (`Apache-2.0`) 与自有 `GPL-3.0-only` 全拼/九键方案 | 许可证链条最干净（单一 AOSP `PinyinIME` 词源，无 LGPL 重链接包袱）；无需改 C++ 引擎即可用 Rime 原生 `speller/algebra` 规则共享同一词表实现九键 `2–9` 映射与多音节组句；单架构安装包预计小于 10 MB | `rime-pinyin-simp` 新词与长句排序弱于大型语言模型；前端会话层须自行实现“禁止学习框路由至无用户词库会话（禁读禁写）”及“`commitText` 失败时调用 `RevertRecentTransaction` 回滚事务” |
| **C2（对照备选）** | 自研 Android 前端 + 薄 JNI 直连 `libime` (`LGPL-2.1-or-later`，不引整套 Fcitx 5 插件框架) + `libime` 官方 `sc.dict` / `zh_CN.lm` | 预编译 24.6 MB KenLM 模型整句质量起点高；`PinyinContext` 原生将选词 `select()` 与学习 `learn()` 分离，可在 `commitText` 成功后才调用 `learn()` | `libime` 无 `2–9` 九键数字音节图解析器，需在 C++ 或会话层自研九键音节网格与锁定重选逻辑；单架构包体约 28–32 MB；需履行 LGPL-2.1 重链接义务，且 `lm_sc.arpa` 仓库未附原始训练语料明细 |

另查明 `rime-luna-pinyin` 混有论坛无证词源与多许可证数据，`rime-ice` 扩展表 `tencent.dict.yaml` 源自带非商用限制的词向量语料，两者均排除在首版默认分发包之外。

## 决定与后果

在 **Phase 1 采用方案 C1**：

1. **前端完全自研并严格控权**：按 [架构说明](../architecture/overview.md) 建立单一 Android 应用模块下的 `ime`、`keyboard`、`session`、`engine`、`settings` 五个职责包。`AndroidManifest.xml` 显式声明 `android:allowBackup="false"`，不引入 WorkManager 等带网络权限的依赖，构建检查以 `aapt2` 强制校验零网络权限。
2. **薄桥接接入 `librime` 并隔离双态会话**：仅以极薄 JNI 封装 `librime` 核心（不引入 `librime-lua`、云同步或跨应用插件）。`engine` 层区分“允许学习的普通会话”与“不挂载 `user_dict` 的只读纯净会话”：密码框直接输入不经引擎；带 `IME_FLAG_NO_PERSONALIZED_LEARNING` 或关闭学习开关时一律走纯净会话，做到既不写也不读个人词频；普通会话在 `InputConnection.commitText` 失败或焦点已切换时立即回滚最近事务。
3. **预编译干净基线词包随包离线分发**：首版纳入 `rime-pinyin-simp`（锁定 `0c6861ef7420ee780270ca6d993d18d4101049d0`，`Apache-2.0`），移除 `stroke` 反查依赖，配套编写 SuKey 自有 `GPL-3.0-only` 26 键全拼与九键代数方案；在构建期预编译出 `.table.bin` / `.prism.bin` 打入 `assets/`，消除首次离线冷启的端侧编译等待，避免在 Git 仓库内使用跨目录相对符号链接。合入当天同步更新 [第三方声明](../../THIRD_PARTY_NOTICES.md)。
4. **保持 `engine` 接口与特定引擎解耦**：`session` 与 `keyboard` 不暴露 `RimeSessionId` 或 Rime 配置细节，为 Phase 2 扩充纯净开放词表或平行评估 `libime`（方案 C2）保留替换空间。

## 验收与何时重审

- **决议生效记录**：维护者已于 2026-12-13 确认本决议为“已接受”，并授权配置本地 Android SDK 原生编译工具链（`cmdline-tools`、NDK 与 CMake），先行推进 Phase 1 第一步“工程骨架与 `librime` 离线首包打通”。
- **Phase 1 验收条件**：以首批可安装 APK 在飞行模式下跑通 [A01–A09](../product/requirements.md) 及合成样本 `CS-01` 至 `CS-06`，实测验证无痕框零读零写、关闭清除基线恢复及最终 APK 合并清单合规。
- **重审触发条件**：① 若在 Phase 1 实现九键局部音节锁定与回删（A03）时发现 `librime` 代数拼写器的交互触击数显著劣于自建音节图且无法在会话层化解；或 ② 进入 Phase 2 后，基于公开可再分发语料扩充的词表在 `librime` 上仍无法满足日常长句命中率要求，届时在既定 `engine` 接口下启动方案 C2（直连 `libime`）受控对照重审。
