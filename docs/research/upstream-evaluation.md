# Android 输入法基底初查

2026-12-13 · 桌面调研 · 路线与引擎均待确认

**建议先验证 B，复用成熟引擎和少量前端能力，自己负责默认体验。** 先对照 Trime 与 Fcitx5 Android，分别观察 Rime 方案和 Fcitx 中文组件。用 Xime 检查九键交互，用 HeliBoard 对照英文编辑。若复用前端的改动扩散到大部分键盘、设置与生命周期，改测 C。尚无理由锁定某款引擎。

## 证据如何读

查阅仓库说明、许可证、部分文件头、构建脚本、服务代码和四个 Android 应用的主清单。下列日期是本次检索到的近期提交样本（UTC），用于说明有维护迹象，不反映响应速度或发布承诺。链接固定到样本提交，另列的独立词库和插件指向各自上游，版本可能不同于 Android 包内版本。

本轮未下载完整项目、编译、安装、抓包或测量命中率。**“有”表示在资料或源码中找到能力线索，“依方案”表示需要相应配置、数据或插件，“待验”表示证据不足。** 出现相关类或配置项不保证发布版默认启用。

## 先分清能直接装什么

| 项目与提交样本 | 所处层次和维护线索 | 技术栈、构建与 Android 成熟度 |
| --- | --- | --- |
| [Xime](https://github.com/ximeiorg/Xime/blob/3f366d9e6f865aa06a9ef38ea0be80502c076921/README.md) · [2026-12-10 · 3f366d9](https://github.com/ximeiorg/Xime/commit/3f366d9e6f865aa06a9ef38ea0be80502c076921) | 完整产品，近期合并文档更新。[版本记录](https://github.com/ximeiorg/Xime/releases)可查九键之外的词库、备份等演进 | Kotlin、Compose、JNI、Rime。已有系统服务和多布局。构建较重，涉及子模块、NDK、CMake 与方案包下载，需区分构建联网和运行联网 |
| [Trime](https://github.com/osfans/trime/blob/726dbd069448fca0f05fa4c5a8753104f0f61c97/README.md) · [2026-12-12 · 726dbd0](https://github.com/osfans/trime/commit/726dbd069448fca0f05fa4c5a8753104f0f61c97) | 成熟 Android 前端，近期维护发布工具，有[稳定与夜间构建](https://github.com/osfans/trime/releases) | Kotlin、JNI、Rime，支持方案和主题。JDK 17、SDK/NDK、CMake、Python、子模块，Windows 还需验证符号链接。复杂度中高 |
| [Fcitx5 Android](https://github.com/fcitx5-android/fcitx5-android/blob/0f4ef1d597e399f72e6e1e7a684e990259eded60/README.md) · [2026-11-28 · 0f4ef1d](https://github.com/fcitx5-android/fcitx5-android/commit/0f4ef1d597e399f72e6e1e7a684e990259eded60) | 完整 Android 移植，近期维护构建元数据。有软键盘、候选展开、插件及实体键盘支持 | Kotlin、原生 C++、Gradle、NDK 与 CMake。含[预构建依赖和多组子模块](https://github.com/fcitx5-android/fcitx5-android/blob/master/.gitmodules)，构建与溯源成本高 |
| [Fcitx 5](https://github.com/fcitx/fcitx5/blob/373a3ad4983ac07054d6ce3967a59c356af942ec/README.md) · [2026-12-01 · 373a3ad](https://github.com/fcitx/fcitx5/commit/373a3ad4983ac07054d6ce3967a59c356af942ec) | 通用输入法框架，样本为版本更新。已有平台移植 | C++、CMake、插件。核心没有可直接交付的 Android 键盘，单独移植需接平台与中文组件，复杂度高 |
| [librime](https://github.com/rime/librime/blob/940d92c2ae9311928c9fcce9ea0e110f00ba2557/README.md) · [2026-12-11 · 940d92c](https://github.com/rime/librime/commit/940d92c2ae9311928c9fcce9ea0e110f00ba2557) | 跨平台转换引擎，近期修复 API 问题。已有移动端和桌面前端 | C++17、CMake、Boost、LevelDB、OpenCC、marisa、yaml-cpp 等。可独立研究算法，Android 仍需桥接、资源部署和界面，集成成本中高 |
| [HeliBoard](https://github.com/HeliBorg/HeliBoard/blob/106386356f0ff5b13ab6617bca4d1cea4d9513e6/README.md) · [2026-11-15 · 1063863](https://github.com/HeliBorg/HeliBoard/commit/106386356f0ff5b13ab6617bca4d1cea4d9513e6) | AOSP / OpenBoard 衍生的完整键盘，样本为版本与翻译更新 | Java、Kotlin、[Gradle 与 NDK](https://github.com/HeliBorg/HeliBoard/blob/main/app/build.gradle.kts)。英文编辑、布局和建议链路成熟，接中文转换需额外开发 |

## 拼音与候选的证据

| 对象 | 26 键全拼 | 九键拼音 | 双拼 | 整句与排序 |
| --- | --- | --- | --- | --- |
| Xime | 有，项目说明资源偏五笔 | 有独立控制器和分段选择 | 可导入 | Rime 方案与模型共同影响，九键长句待验 |
| Trime | 有简体拼音方案依赖 | 有[社区适配记录](https://github.com/osfans/trime/issues/916)，默认消歧与回删待验 | 依方案 | Rime 可组句，排序依词库与配置 |
| Fcitx5 Android | 官方列为内置 | 官方说明未确认触屏九键，[布局讨论](https://github.com/fcitx5-android/fcitx5-android/issues/377)需结合实机验证 | 内置 | 中文插件与 libime 有句候选和语言模型路径 |
| Fcitx 5 | 需中文插件 | 需前端和引擎配合 | 需中文插件 | 框架传递候选，质量由插件决定 |
| librime | 依拼音方案 | 需数字映射、选音和前端协作 | 有[独立方案](https://github.com/rime/rime-double-pinyin) | script translator 支持造句、用户词典与排序 |
| HeliBoard | 未确认内置拼音转换 | 未确认 | 未确认 | 查到词级建议，未确认中文组句。参见[语言说明](https://github.com/HeliBorg/HeliBoard/wiki/1.-Languages) |

数字键盘能显示 2–9 只是起点。`64` 同时可以是 `ni` 或 `mi`。要测选音、锁定一段、删回上一段以及 `64426` 到“你好”的总操作数。双拼也应验证目标方案和提示，单有导入入口不算开箱可用。

| 对象 | 下一词预测与本地学习 | 纠错和中英文混输 |
| --- | --- | --- |
| Xime | 有预测与词频相关实现，需查模型来源和学习开关 | [服务源码](https://github.com/ximeiorg/Xime/blob/3f366d9e6f865aa06a9ef38ea0be80502c076921/app/src/main/java/com/kingzcheung/xime/service/XimeInputMethodService.kt)涉及九键、纠错候选及中英切换。所称混输不能直接等同于任意中英混句 |
| Trime | [子模块](https://github.com/osfans/trime/blob/develop/.gitmodules)含预测扩展，学习由 Rime 管理。默认启用情况待验 | 依输入方案与插件，需测错拼、英文保留和大小写 |
| Fcitx5 Android | 内置中文组件对应的上游有预测与学习实现。需复核实际锁定版本 | 有 QWERTY 纠错与英文候选选项。九键纠错与混句仍待验 |
| Fcitx 5 | 框架无统一学习策略，按加载插件判断 | 取决于输入组件，不能从桌面插件推定手机体验 |
| librime | 具备用户词典更新。整句排序和上屏后预测是两项能力，后者需另验扩展 | [script_translator.cc](https://github.com/rime/librime/blob/940d92c2ae9311928c9fcce9ea0e110f00ba2557/src/rime/gear/script_translator.cc)有可配置纠错。混输依方案与词表，非上下文纠错质量证明 |
| HeliBoard | [InputLogic](https://github.com/HeliBorg/HeliBoard/blob/106386356f0ff5b13ab6617bca4d1cea4d9513e6/app/src/main/java/helium314/keyboard/latin/inputlogic/InputLogic.java)可见建议、用户历史和隐私模式 | 有英文自动纠错。拼音与英文共用一个组合串的支持待验 |

Fcitx 能力的具体依据为 [libime 的句候选与学习](https://github.com/fcitx/libime/blob/master/src/libime/pinyin/pinyincontext.cpp)、[拼音配置](https://github.com/fcitx/fcitx5-chinese-addons/blob/master/im/pinyin/pinyin.h)和[预测实现](https://github.com/fcitx/fcitx5-chinese-addons/blob/master/im/pinyin/pinyin.cpp)。配置还涉及云拼音，需确认构建中实际包含的组件及开关。上述证据没有量化准确率。

## 离线边界与许可初筛

| 对象 | 离线与隐私检查 | 许可和 GPL-3.0-only 复用初判 |
| --- | --- | --- |
| Xime | [主清单](https://github.com/ximeiorg/Xime/blob/3f366d9e6f865aa06a9ef38ea0be80502c076921/app/src/main/AndroidManifest.xml)含 INTERNET、RECORD_AUDIO、网络状态等权限。本地引擎可作离线候选，完整首启待验。声明权限不能证明上传 | [LICENSE](https://github.com/ximeiorg/Xime/blob/3f366d9e6f865aa06a9ef38ea0be80502c076921/LICENSE)为 GPLv3，抽查的服务文件未见版本后缀，需核清 only 或 later。[说明](https://github.com/ximeiorg/Xime/blob/3f366d9e6f865aa06a9ef38ea0be80502c076921/README.zh-CN.md)排除品牌资产。模型另查 |
| Trime | [主清单](https://github.com/osfans/trime/blob/726dbd069448fca0f05fa4c5a8753104f0f61c97/app/src/main/AndroidManifest.xml)未见 INTERNET，声明开机广播、通知、振动。需验证自动备份与外部方案读写 | [LICENSE](https://github.com/osfans/trime/blob/726dbd069448fca0f05fa4c5a8753104f0f61c97/LICENSE)为 GPLv3，[服务源码](https://github.com/osfans/trime/blob/726dbd069448fca0f05fa4c5a8753104f0f61c97/app/src/main/java/com/osfans/trime/ime/core/TrimeInputMethodService.kt)标 GPL-3.0-or-later，有按 v3 组合路径，保留原标识 |
| Fcitx5 Android | [主清单](https://github.com/fcitx5-android/fcitx5-android/blob/0f4ef1d597e399f72e6e1e7a684e990259eded60/app/src/main/AndroidManifest.xml)未见 INTERNET。审查跨应用插件、IPC 与[备份排除项](https://github.com/fcitx5-android/fcitx5-android/blob/master/app/src/main/res/xml/data_extraction_rules.xml) | [LICENSE](https://github.com/fcitx5-android/fcitx5-android/blob/0f4ef1d597e399f72e6e1e7a684e990259eded60/LICENSE)为 LGPL 2.1，[服务源码](https://github.com/fcitx5-android/fcitx5-android/blob/0f4ef1d597e399f72e6e1e7a684e990259eded60/app/src/main/java/org/fcitx/fcitx5/android/input/FcitxInputMethodService.kt)标 LGPL-2.1-or-later。可评估组合，需核对链接方式、预编译库与插件 |
| Fcitx 5 | 核心库无独立 Android 权限结论，本地组合可行。插件能改变数据边界 | [LGPL 2.1 文本](https://github.com/fcitx/fcitx5/blob/master/LICENSES/LGPL-2.1-or-later.txt)与[引擎接口](https://github.com/fcitx/fcitx5/blob/373a3ad4983ac07054d6ce3967a59c356af942ec/src/lib/fcitx/inputmethodengine.h)的 or-later 声明一致。逐库复核 |
| librime | 本地方案可离线加载。用户库、同步目录和扩展脚本需隔离。权限看宿主 | [BSD-3-Clause](https://github.com/rime/librime/blob/940d92c2ae9311928c9fcce9ea0e110f00ba2557/LICENSE)有与 GPLv3 组合路径。保留版权、免责与限制，依赖和语言数据另审 |
| HeliBoard | 自述离线，[主清单](https://github.com/HeliBorg/HeliBoard/blob/106386356f0ff5b13ab6617bca4d1cea4d9513e6/app/src/main/AndroidManifest.xml)未见 INTERNET，有联系人和用户词典权限。需核查授权触发点与存储范围 | [LICENSE](https://github.com/HeliBorg/HeliBoard/blob/106386356f0ff5b13ab6617bca4d1cea4d9513e6/LICENSE)与[服务源码](https://github.com/HeliBorg/HeliBoard/blob/106386356f0ff5b13ab6617bca4d1cea4d9513e6/app/src/main/java/helium314/keyboard/latin/LatinIME.java)需合读，示例为 Apache-2.0 AND GPL-3.0-only。图标另有 CC BY-SA 4.0 条件，排除可选闭源滑行库 |

四份主清单均可见 `allowBackup="true"`。实际范围受排除项、系统版本和厂商实现影响。未声明联网权限仍需查变体合并清单、插件进程、系统[云备份和设备迁移](https://developer.android.com/identity/data/autobackup)。上线前需按[许可流程](../legal/licensing.md)核对所有分发文件，目前没有任何候选获得整体放行。

### 词库与模型单独看

- Xime 的构建说明提到方案包与校验值，预测和纠错还涉及额外模型。优先测现代常用词、专名和长句，逐包核对训练来源说明、权重与分发条件。
- Trime 引用的[袖珍简化字拼音词表](https://github.com/rime/rime-pinyin-simp/blob/master/pinyin_simp.dict.yaml)说明来自 AOSP，仓库附 [Apache-2.0](https://github.com/rime/rime-pinyin-simp/blob/master/LICENSE)。适合作小型基线，需检查词表源头及实际打包文件。另一个 Rime 方案[朙月拼音](https://github.com/rime/rime-luna-pinyin/blob/master/LICENSE)附 LGPLv3 文本，不能沿用引擎的 BSD 声明。
- Fcitx 两项都要追到具体中文组件。[libime 构建脚本](https://github.com/fcitx/libime/blob/master/data/CMakeLists.txt)分别获取词表与语言模型。核对每份压缩包的许可、校验值、预测数据生成过程和最终 APK 内容。上游仓库许可无法替代数据授权。
- HeliBoard 支持独立词典，词表来源和质量各异。先作英文基线，另查每份词典的再分发和修改条件。

## 改造和维护成本

以下为工程估计，尚无实测工时。将搜狗等主流键盘作为相同任务的手工对照，不复制专有数据或素材。

| 对象 | UI 可改性与耦合 | 跨平台价值与长期成本 | 最值得对比的体验差距 |
| --- | --- | --- | --- |
| Xime | Compose 可改，九键、预测和服务状态互相配合，抽取不轻 | Rime 可迁移，整包裁剪与跟进成本高 | 九键局部重选、首启、默认全拼词汇 |
| Trime | [主题配置](https://github.com/osfans/trime/blob/develop/app/src/main/assets/shared/trime.yaml)灵活，服务经 JNI 绑定 Rime | 方案可复用，部署与主题兼容成本中高 | 无配置首启、九键消歧、默认纠错 |
| Fcitx5 Android | 主题可改，README 将布局自定义列为计划，需改前端 | 框架与插件分层有利于替换，原生依赖和插件升级成本高 | 九键触控、长句选择、英文保留 |
| Fcitx 5 | 引擎接口与前端分离，无现成移动 UI | 多平台价值高，独立移植维护面大 | 需配合前端测候选延迟、触控与能耗 |
| librime | 无 UI，前端自由度高，需承担部署与会话控制 | 多个平台已有接入，桥接和数据维护成本中高 | 同词库下的长句、错拼和新词恢复 |
| HeliBoard | 布局与主题灵活，英文编辑和建议逻辑相连 | Android 专用部分多，接入中文组合与候选成本高 | 先比较英文回删、长按和光标，再测中文能力缺口 |

## 三条路线与下一次实验

| 路线 | 收益 | 主要代价与选择条件 |
| --- | --- | --- |
| A · 分叉完整 Android 输入法 | 最快获得可操作参照，沿用成熟系统集成 | 承接升级冲突、权限、品牌与数据包。只有当最小裁剪即可满足隐私和九键要求，且维护差异小，才优先考虑 |
| B · 引擎加部分现有前端，重做产品层 | 复用服务生命周期、桥接或候选处理经验，自己控制默认布局、学习和权限 | **优先验证**。先找可单独测试、授权清晰的边界，记录实际需要同步的上游文件。若必须连带设置、插件和大部分 UI，收益会下降 |
| C · 成熟引擎加自研 Android 前端 | 可控制服务、无障碍、九键和数据流，减少对整套前端的依赖 | 自担组合文本、光标、宿主兼容、触摸与回归。当 B 无法隔离隐私写入或需广泛重写时，用 C 作对照 |

1. **先确认范围。** 建议允许在仓库外分别构建固定版本的 Trime 和 Fcitx5 Android，记录 JDK、SDK、NDK、子模块、数据包来源、失败原因和包体。Xime、HeliBoard 只作交互参照。
2. **先查硬条件。** 用空数据、飞行模式验证首次启用和输入。查最终清单、备份、日志及禁止学习时的落盘。核对引擎在选词与真正上屏之间何时学习。来源不清的数据不进入分发候选。
3. **再测默认体验。** 相同设备跑 [A01–A09](../product/requirements.md)，记录版本和学习状态。先比较各自默认组合，若能合法使用同一词表，再做受控实验。报告首屏命中、额外操作、延迟 P95 和内存。不同词库的差异不可直接归因于引擎。
4. **提交决策。** 交付构建复现记录、授权缺口、体验差异和需持续维护的前端文件。由维护者确认路线、引擎和数据包后写入 [ADR](../decisions/README.md)，再开始 Android 工程。
