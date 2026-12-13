# 工程骨架与 librime 离线首包 — 验证办法

## 测试准备与共同约束

构建环境使用本地 OpenJDK 21、Android SDK 34（`platforms;android-34`、`build-tools;34.0.0`）以及通过 `sdkmanager` 安装的 Android NDK、CMake 与 Ninja；宿主机词表预编译与本地 JNI 单元测试复用本机 MSVC 工具链编译同一套 `librime` + `sukey_rime_jni` C++ 源码，确保测试执行的是真实 `librime 1.18.0` 引擎与真实预编译 `.table.bin` / `.prism.bin`，而非内存桩替身。每次单元测试均在独立临时目录创建和销毁用户词库（`*.userdb`），不污染工程目录。

### 持续复用的合成测试样本集（CS-01 至 CS-06）

承接自 Phase 0 归档工作区，其中 `CS-01`、`CS-02`、`CS-06` 为本工作区自动化回归必测项，`CS-03` 至 `CS-05` 在本阶段一并验证引擎/会话层基础能力并在后续键盘工作区补齐 UI 交互：

| 样本编号 | 布局与按键序列 | 期望结果与本阶段验证范围 | 关联场景 |
| --- | --- | --- | --- |
| `CS-01` | 26 键 `nihao`；九键 `64426`；选词后退格 | **本阶段自动化必测**：全拼与九键首屏均产出“你好”，选定后仅向 `CommitSink` 提交一次且清空拼写串 | A02、A03 |
| `CS-02` | 九键 `64`（`ni`/`mi`）、`9464`（`xing`/`ying`），锁定音节与回删重选 | **本阶段自动化必测**：九键会话能列出对应候选拼音音节（如 `64` 同时覆盖 `ni` 与 `mi`），筛选/锁定音节可精确收窄候选（选出“你”或“米”、“行”或“赢”），回删可撤销音节锁定而不必切回 26 键 | A03 |
| `CS-03` | `jintiantianqihenhao`、`womenmingtiankaishiceshi` | 引擎基于预编译 `rime-pinyin-simp` 能给出合理整句或分段组词结果 | A04 |
| `CS-04` | 邻键错拼 `nihai` | 保留合法原拼“你还”且手动点选优先，不静默篡改已选文本 | A04 |
| `CS-05` | 中文“会议”、英文 `Room`、数字 `203`、符号 `!` | 会话切换 `QWERTY_26` / `PINYIN_T9` / `ENGLISH` 时状态清理干净，英文模式直接提交无残留拼写串 | A05 |
| `CS-06` | 普通框、禁止学习框、密码框与提交失败场景下重复输入 `sujianceshi` → 逐字组词选成“素键测试” | **本阶段自动化必测**：① 普通框开启学习并确认 `commitText` 成功后，再次输入 `sujianceshi` 能观察到自造词/词频提升；② 禁止学习框（`IME_FLAG_NO_PERSONALIZED_LEARNING`）与关闭学习开关时，既不读取上述已学词条，也不写入新记录；③ 密码框直接透传字符不产生候选与学习；④ `commitText` 返回失败或焦点切换时回滚事务，不留脏词频；⑤ 调用彻底清除后恢复初始干净基线 | A06–A08 |

## 验证场景

### ES-01：第三方源码校验值、许可证与纯文本工作树检查

检查 `data/dictionaries/pinyin-simp/`、`licenses/`、`THIRD_PARTY_NOTICES.md` 与原生构建拉取脚本：所有外部源码归档均须配置固定 SHA-256 校验（哈希不符必须立即失败），所有新增自有源文件头均含 `SPDX-License-Identifier: GPL-3.0-only`，工作树内无 `.jar`、`.png`、`.so`、`.bin` 等任何二进制文件。若 `node tools/audit.mjs worktree` 报二进制或邮箱命中，先检查是否误将 `build/` 外目录用作下载缓存或漏写 `.gitignore`。

### ES-02：构建期离线词典预编译与确定性检查

运行 Gradle 词表预编译任务，由宿主机 `sukey_dict_compiler` 读取 `data/dictionaries/pinyin-simp/pinyin_simp.dict.yaml` 与 `android/app/src/main/assets/schemas/*.yaml`，在 `android/app/build/generated/rimeAssets/rime/` 下生成 `build/pinyin_simp.table.bin`、`build/sukey_pinyin.prism.bin`、`build/sukey_t9_pinyin.prism.bin`、`build/pinyin_simp.reverse.bin` 及编译态 `.schema.yaml` / `default.yaml`。预期无需联网即可完成词典编译，且纯净方案（`*_clean`）复用同一份 `.table.bin` 与 `.prism.bin`，不重复生成第二份词表二进制。若编译失败，先查看 `sukey_dict_compiler` 标准错误输出中的 YAML 语法或拼写代数规则报错。

### ES-03：APK 构建、合并清单零网络权限与 `allowBackup="false"` 校验

执行 `./gradlew assembleDebug`（或通过仓库 Gradle 启动脚本执行 `:app:assembleDebug`）产出首个可安装 APK，随后使用 Android SDK `aapt2` 检查该 APK：

1. `aapt2 dump permissions <apk>`：预期**不包含** `INTERNET`、`ACCESS_NETWORK_STATE`、`ACCESS_WIFI_STATE`、`WAKE_LOCK`、`FOREGROUND_SERVICE`、`RECORD_AUDIO`、`READ_CONTACTS` 等任何联网或越界权限。
2. `aapt2 dump xmltree <apk> --file AndroidManifest.xml`：预期 `<application>` 的 `android:allowBackup` 为 `false`，且包含 `android.permission.BIND_INPUT_METHOD` 保护的 `SuKeyInputMethodService`。
3. 检查 APK 压缩包条目：确认 `lib/arm64-v8a/libsukey_rime_jni.so`、`lib/x86_64/libsukey_rime_jni.so` 与 `assets/rime/build/pinyin_simp.table.bin`、`sukey_pinyin.prism.bin`、`sukey_t9_pinyin.prism.bin` 已随包打入，且原始 `pinyin_simp.dict.yaml` 未打入安装包。

若出现非预期权限，用 Gradle `--scan` 或查看 `build/intermediates/merged_manifests/` 的 `manifest-merger-blame` 文件定位注入该权限的依赖并移除。

### ES-04：真实 `librime` 引擎与双态会话自动化回归（CS-01、CS-02、CS-06）

运行 `:app:testDebugUnitTest`，由 JUnit 加载真实编译出的原生 `sukey_rime_jni` 动态库与预编译词典资产，逐项断言：

- **CS-01**：26 键输入 `nihao` 与九键输入 `64426`，首屏候选均包含“你好”；提交成功后会话清空，只产生一次上屏调用。
- **CS-02**：九键输入 `64` 时返回可选音节 `ni` 与 `mi`，筛选 `ni` 可选“你”、筛选 `mi` 可选“米”；输入 `9464` 可在 `xing`（“行”）与 `ying`（“赢”）间消歧，回删可撤销音节锁定。
- **CS-06 与隐私铁律**：
  - 密码场景（`InputScene.PASSWORD`）按键直接原样提交，候选列表为空，不调用引擎组词。
  - 普通场景（`InputScene.NORMAL` + 学习开启）输入 `sujianceshi` 分步选成“素键测试”且 `commitText` 返回 `true` 后，再次输入 `sujianceshi` 首选或候选列表即出现已学词条“素键测试”。
  - 切到禁止学习场景（`InputScene.NO_PERSONALIZED_LEARNING`）或关闭学习开关后输入 `sujianceshi`，**候选列表中不得出现刚才个人学到的“素键测试”**（证明零读取），且在该场景下完成选词上屏后切回普通框，个人词库无新增词条（证明零写入）。
  - 在普通场景选词但模拟 `CommitSink.commitText` 返回 `false`（连接断开）或会话世代号已过期时，触发回滚后再次查询，该词条不得被记入个人词频。
  - 调用 `clearPersonalData()` 后，普通场景再次输入 `sujianceshi`，“素键测试”消失，恢复初始干净基线。

### ES-05：全仓文档链接、离线手册与公开隐私审计

在仓库根目录依次执行：

```sh
node tools/audit.mjs worktree
node tools/check-docs.mjs
node .agents/skills/visual-arch-docs/scripts/verify_static_docs.mjs docs/visual
git diff --check
```

预期全部零报错退出。

## 本地实测记录（2026-12-13）

- **ES-01 & ES-02（本地实测通过）**：`node tools/build-host-native.mjs` 校验全部锁定源码归档哈希，产出共享 `pinyin_simp.table.bin`（`1,475,920` 字节）、`pinyin_simp.reverse.bin`（`103,592` 字节）、`sukey_pinyin.prism.bin`（`28,100` 字节）与 `sukey_t9_pinyin.prism.bin`（`31,380` 字节）。
- **ES-03（本地实测通过）**：`:app:assembleDebug` 产出 `app-debug.apk`（`27,270,921` 字节，含 `arm64-v8a` 与 `x86_64` 双架构原生库与预编译词典）；`aapt2 dump permissions` 输出仅 `package: org.sukey.ime`（零权限申请），`aapt2 dump xmltree` 确认 `android:allowBackup=false` 与 `android.permission.BIND_INPUT_METHOD` 服务保护。
- **ES-04（本地实测通过）**：`:app:testDebugUnitTest`（`SuKeyEngineAndSessionTest` 共 3 项真实 JNI 原生测试，耗时 `0.55s`，`failures=0, errors=0`）完整通过 `CS-01`、`CS-02`、`CS-06`（含无痕会话零读写隔离、凭据框直通、上屏失败事务回滚与个人词频彻底清除）。
- **未执行项说明**：本阶段按边界未展开完整触控键盘视图与设置页，未连接真机或启动模拟器执行 `A01–A09` 交互测试。
