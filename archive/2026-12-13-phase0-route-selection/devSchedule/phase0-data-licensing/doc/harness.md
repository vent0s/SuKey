# 词库与授权合规核查 — 验证办法

## 核查准备与共同约束

所有授权核查均锚定不可变的公开版本标识：Git 仓库记录完整 40 位提交哈希与受检文件的相对路径，外部压缩包或词表文件记录官方源与 SHA-256 校验值。所有第三方仓库与发行包均在仓库外系统临时目录检出核验，审阅完毕即清理，不把第三方原始包带入本仓库。

引用上游版权声明时保留准确事实；若上游源码头含个人电子邮箱（会触发本仓库 `tools/audit.mjs` 的公开邮箱拦截规则），在 Phase 0 调研与规划文档中统一用上游固定提交链接指代原始文件位置，绝不为绕过扫描而删改第三方许可文本。

## 核查场景与执行结果

### DL-01：代码与传递依赖许可证兼容性核查（已通过 · 2026-12-13）

针对锁定提交的主测前端、引擎及全部子模块，逐项核对了根 `LICENSE`、`REUSE.toml`、`LICENSES/` 目录、源文件 SPDX 头部以及 `CMakeLists.txt` / Gradle 构建依赖：

- 核实 `librime` (`940d92c2ae9311928c9fcce9ea0e110f00ba2557`) 为 `BSD-3-Clause`，其 `CMakeLists.txt` 必需原生依赖（Boost 1.83+、`yaml-cpp`、`leveldb`、`marisa-trie`、`OpenCC`、`glog`）均与 `GPL-3.0-only` 兼容。
- 全仓扫描 `libime` (`53df6a248793f9a00c1769e658630de313f3e419`) 与 `fcitx5-chinese-addons` (`b3f3e7710f4a7f76361399833075c3a8f185590d`) 的 `SPDX-License-Identifier`，确认主体为 `LGPL-2.1-or-later`（含 `kpu/kenlm` `4cb443e6...` 及其 BSD 子组件），`pinyin.lua` 为 `GPL-2.0-or-later`，**零 `GPL-2.0-only` 冲突文件**；同时识别并排除 `scel2org5`、`cloudpinyin` 及 `fcitx5-android/prebuilt` 预编译二进制子模块。
- 核实 `Xime` (`3f366d9e...` / `v3.6.0` APK) 缺少源文件级 `-or-later` 标识且含商业预设命名与无源码模型，整体列入排除清单。

### DL-02：词表、方案与模型源头及再分发权核验（已通过 · 2026-12-13）

对候选拼音方案、词表源文件与语言模型执行了两层向上溯源与 SHA-256 留证：

- **通过准入**：`rime/rime-pinyin-simp` (`0c6861ef7420ee780270ca6d993d18d4101049d0`) 根许可 `Apache-2.0`，`pinyin_simp.dict.yaml`（SHA-256 `e341598343a0f0f2035bb1aafc34a7f3bb7887deeecb3f60796262aaa2983e6b`）文件头确认单一上游为 AOSP `packages/inputmethods/PinyinIME.git`，允许修改与按 GPLv3 随包离线再分发。
- **条件性备选**：`fcitx/libime` 的 `dict-20260907.tar.zst`（SHA-256 `fb75a179065e690dfc4559ce1807cbaf4fbe4f0111a5005615be9f435e6b9d76`）与 `lm_sc.arpa-20260629.tar.zst`（SHA-256 `06808333b9173e5374cf2cb5afc12d08f5625bf9abb536489cac376fc05f2e7f`）在 `REUSE.toml` 标注为 `LGPL-2.1-or-later` 且由纯文本/ARPA 编译，但未附原始训练语料清单。
- **拦截排除**：成功识别并拦截 `rime-luna-pinyin` (`84685a7e...`，混有论坛“三拼簡繁詞庫 0.9”与多许可证词源) 及 `rime-ice` (`31ab2d1b...`，`tencent.dict.yaml` 源自非商用限制词向量语料，`8105.dict.yaml` 引用无开源许可的个人学术网页字频)，防止了“只看仓库根许可证而漏查复合语料污染”的常见合规事故。

### DL-03：首批分发白名单与 GPLv3 义务完整性复核（已通过 · 2026-12-13）

已按 [第三方声明](../../../../../THIRD_PARTY_NOTICES.md) 的四组必填要素与 [许可管理](../../../../../docs/legal/licensing.md) 的分发前核对表，完成 `librime`（含原生依赖）与 `rime-pinyin-simp` 的准入草稿编撰，全文归档于 [2026-12-13 核查实录](历史/2026-12-13-代码依赖与词表两层授权核查实录.md)。所有白名单项均支持从纯源码与纯文本词表完整重建，无闭源预编译二进制依赖。

### DL-04：仓库合规与公开审计回归（已运行验证 · 2026-12-13）

核实本仓库根 `LICENSE` 未被改动，[第三方声明](../../../../../THIRD_PARTY_NOTICES.md) 在 Phase 1 实际合入前保持零引入真实记录，并在仓库根目录执行：

```sh
node tools/audit.mjs worktree
node tools/check-docs.mjs
git diff --check
```

全部零报错通过。

## 自动化进展

- **已运行自动化**：`DL-04` 中的 `tools/audit.mjs worktree`、`tools/check-docs.mjs` 与 `git diff --check` 已随本轮文档落盘执行通过。
- **Phase 1 后续自动化计划**：待选型 ADR 获批并建立 Android 工程与 `data/dictionaries/` 目录后，补充针对自有源码 `SPDX-License-Identifier: GPL-3.0-only` 文件头及词表校验值清单的 CI 检查。
