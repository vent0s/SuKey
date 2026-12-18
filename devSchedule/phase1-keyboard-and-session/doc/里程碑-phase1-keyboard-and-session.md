# 双布局键盘、简繁与标杆交互 — 里程碑

完成本工作区后，用户在 Android 系统启用素键即可使用对标主流输入法核心肌肉记忆、同时剥离一切广告与联网杂讯的完整键盘界面：涵盖雾白浅色/石墨深色双主题、26 键全拼（三排顶标上滑/长按输数符、空格两侧双标点）、九键拼音（左栏音节筛选与退格解锁）、OpenCC 词组级简繁一键切换、候选词长按悬浮菜单单条删除本地词、9 类符号/特殊符号与 7 类 Emoji 一体化中心（不含颜文字），以及快捷控制宫格与光标十字编辑面板（覆盖 [验收场景 A02–A06](../../../docs/product/requirements.md)）。首版按 [ADR 0004](../../../docs/decisions/0004-neural-handwriting-route.md) 不纳入真机手写识别，仅在布局模型中预留未来扩展槽位。

**当前进度：已完成（一至三阶段代码、构建期 OpenCC 资产预编译、`KS-01` 真实原生回归及 Debug/Release 双包编译审计均已通过；真机触控交互留待 `phase1-privacy-and-settings` 第二阶段飞行模式真机一并冒烟）。** 验证场景与执行结论统一见 [harness.md](harness.md)。

## 共用约束与文档出口

- **架构与权限红线**：`keyboard` 视图层只发送意图并渲染不可变 `SessionViewState`，不直接持有 `InputConnection` 或 `librime` 原生句柄；触感反馈优先采用无需额外清单权限的 Android `View.performHapticFeedback` 系统键盘触感常量，保持合并清单**零 `<uses-permission>`**。
- **许可证与资产规则**：所有新增自有源码标注 `SPDX-License-Identifier: GPL-3.0-only`；构建期随包打入的 OpenCC `s2t` 转换资产保持在生成目录接入，不在未忽略工作树提交二进制产物。
- **正式文档归属**：完成后同步更新 [架构说明](../../../docs/architecture/overview.md)、[离线架构手册](../../../docs/visual/architecture.html) 与 [变更记录](../../../CHANGELOG.md)。

## 第一阶段：补齐薄 JNI 单条删词与 OpenCC 词组级简繁切换

在 `engine` 与 `session` 层扩展两项原型定稿能力：① 薄 JNI 封装 `librime` 单条候选词删除接口（对应长按悬浮菜单“删除该本地词条”，仅在普通允许学习会话下移除 `userdb` 中对应个人词条并即时刷新当前拼写候选，禁止操作基础词库或无痕会话）；② 在构建期预编译并打包 OpenCC `s2t` 词典资产，在全拼与九键方案（含 `*_clean` 伴生方案）接入 `simplifier` 简繁开关，支持空闲态与组词中途实时切换简体/繁体输出。

完成条件：通过 [harness.md](harness.md) 中的 `KS-01`；真实原生 `librime` 单元测试覆盖单条本地词删除与 OpenCC 多义词组转换（如区分“發現/頭髮”“後面”）。本阶段**已完成**（`sukey_dict_compiler` 构建期产出 `STPhrases.ocd2`、`STCharacters.ocd2`、`CJK_Compatibility_Ideographs.ocd2` 与 `sukey_s2t.json`，四套方案均接入 `simplifier@traditionalize`，薄 JNI 校验 `user_phrase` / `user_table` 类型并拦截无痕方案删词，`SuKeyEngineAndSessionTest` 全部 5 项测试通过）。

## 第二阶段：落地 26 键/九键触控键盘、上滑手势与候选长按悬浮菜单

在 `keyboard` 与 `assets/layouts/` 实现雾白浅色/石墨深色双主题键盘视图、按键放大气泡及定长防重入的退格长按连删保护：

- **纯净顶部工具栏与组词栏**：空闲态仅保留 `☷` 快捷开关宫格（含单手模式靠左/靠右）、`26键/九键`、`简/繁`、`I 光标`、`😊`、`符`、`⚙` 与 `⌄` 收起键盘；组词态展示分段音节串、横向候选条、右侧 `⌄` 多行候选展开面板，以及长按候选弹出的悬浮操作菜单（删除单条本地词 / 置顶）。
- **26 键与九键主布局**：26 键支持三排字母向上轻滑（或长按）输入顶标数字 `1–0` 与常用符号，底行采用 `，` 与 `。` 夹持空格键；九键左栏空闲放常用标点、组词切为可滚音节筛选栏，`1` 键空闲输 `，`、组词输分词 `'`。

完成条件：通过 [harness.md](harness.md) 中的 `KS-02` 与 `KS-03`（对应 A02–A04）。本阶段**已完成**（在 `org.sukey.ime.keyboard` 落地 `SuKeyThemePalette` 与 `SuKeyKeyboardView`，采用视图内 `FrameLayout` 浮层实现按键放大气泡、多行候选展开与长按删词/置顶悬浮菜单，并在全局 `ACTION_UP` / `ACTION_CANCEL` / 卸载失焦与删空边界统一清理退格连删定时器；已合入 Debug/Release APK，待连接真机复核触控体验）。

## 第三阶段：落地 123 数字层、9 类符号/Emoji 中心、光标面板与跨框隔离

实现 `123` 数字与快捷符号键盘、左侧纵向分类 + 右侧网格的 **符号与 Emoji 一体化中心**（9 类符号含特殊符号 `★◆♥♪℃™§※`、数学单位、序号、注音、希腊字母、箭头制表，配直白的 `↩ 选完回键盘` / `🔒 锁定面板` 开关；7 类 Emoji 含仅在普通学习态更新的“最近使用”，不含颜文字），以及 `I 光标` 十字编辑面板（移动光标、行首/行尾、复制/粘贴，密码框自动禁用剪贴板并收起候选栏）。

完成条件：通过 [harness.md](harness.md) 中的 `KS-04` 与 `KS-05`（对应 A05、A06）。本阶段**已完成**（在 `SymbolAndEmojiCatalog`、`SuKeyKeyboardView`、`InputSessionController` 与 `SuKeyInputMethodService` 落地 `123` 数字层、9 类符号 + 7 类 Emoji 中心、`↩ 选完回键盘` / `🔒 锁定面板` 切换、单手模式与 `I 光标` 面板，密码框自动隐藏候选并禁用剪贴板操作；待真机复核）。

---

## 修订与维护信息

- 2026-12-14：完成第一至第三阶段全部代码落地、`KS-01` 原生 JUnit 自动化测试及 Debug/Release APK 编译与 `aapt2` 零权限校验。
- 2026-12-14：依据本地静态 HTML 产品原型审阅结论，升级为常规工作区，纳入去广告主流标杆工具栏、26 键上滑、长按单条删本地词、OpenCC 词组级简繁、9 类特殊符号与 Emoji 面板（移除颜文字，明确“选完回键盘 / 锁定面板”文案），并将手写输入按 [ADR 0004](../../../docs/decisions/0004-neural-handwriting-route.md) 明确划归 Phase 2。
- 工作区类型：常规实施工作区（键盘视图、简繁与连续输入交互）
- 所属规划索引：[devSchedule/README.md](../../README.md)
- 最近更新：2026-12-14
- 正式文档出口：[overview.md](../../../docs/architecture/overview.md)、[requirements.md](../../../docs/product/requirements.md)、[architecture.html](../../../docs/visual/architecture.html)、[CHANGELOG.md](../../../CHANGELOG.md)
