# 第三方声明 · Third-party notices

SuKey 自有源码（含 Android 应用骨架、JNI 桥接、会话控制、全拼与九键方案配置及离线静态架构手册）采用 [GNU GPL 第 3 版](LICENSE)（仅第 3 版，`GPL-3.0-only`）发布。以下登记当前构建与安装包实际纳入的第三方代码与词表资产；审查与升级规范见 [许可管理](docs/legal/licensing.md)。

## 1. 基础中文词表资产（随仓保存纯文本源文件）

### rime-pinyin-simp（袖珍简化字拼音词表）

- **用途**：Phase 1 离线简体中文基础单字与词组词表，供 26 键全拼方案（`sukey_pinyin`）与九键代数方案（`sukey_t9_pinyin`）共享。
- **上游链接与锁定版本**：`https://github.com/rime/rime-pinyin-simp`，提交 `0c6861ef7420ee780270ca6d993d18d4101049d0`（上游源码归档 `.tar.gz` SHA-256：`46f37114a7929ecc01003a236803c8b1e5198382e6a21f83fae036604a6b08bf`）。原始词表源自 Android Open Source Project `platform/packages/inputmethods/PinyinIME.git`。
- **版权与许可证**：原始词表版权归属 The Android Open Source Project，Rime 词表封装归属 `rime-pinyin-simp` 贡献者；许可证标识为 `Apache-2.0`，全文见 [data/dictionaries/pinyin-simp/LICENSE](data/dictionaries/pinyin-simp/LICENSE)（SHA-256 `cfc7749b96f63bd31c3c42b5c471bf756814053e847c10f3eb003417bc523d30`）。
- **本地修改与分发位置**：纯文本源文件 [pinyin_simp.dict.yaml](data/dictionaries/pinyin-simp/pinyin_simp.dict.yaml)（SHA-256 `e341598343a0f0f2035bb1aafc34a7f3bb7887deeecb3f60796262aaa2983e6b`）原样保留未作修改，详见 [SOURCE.md](data/dictionaries/pinyin-simp/SOURCE.md)。构建期由宿主机 `sukey_dict_compiler` 预编译为 `pinyin_simp.table.bin`、`pinyin_simp.reverse.bin`、`sukey_pinyin.prism.bin` 与 `sukey_t9_pinyin.prism.bin` 打包至 APK `assets/rime/build/`。
- **源码获取与署名展示**：完整词表源文件随本仓库公开提供；应用内将在设置“开源许可与第三方声明”离线页面展示本声明与 `Apache-2.0` 全文。

## 2. 原生转换引擎及 C++ 编译依赖（构建期按固定哈希校验拉取源码编译）

下列组件不在 Git 工作树中混入上游源码副本，统一由 [tools/fetch-native-deps.mjs](tools/fetch-native-deps.mjs) 按锁定提交哈希或归档 SHA-256 校验拉取至已忽略的 `android/app/build/native-src/`，以 CMake 静态链接编译进 APK 内的 `lib/<abi>/libsukey_rime_jni.so`（未作上游源码删改）。各组件完整许可证原文均随仓存放于 `licenses/` 目录，二进制发布时在同一发布渠道提供完整对应源码与构建脚本：

| 组件名称与用途 | 上游仓库 / 官方地址 | 锁定提交或版本与归档 SHA-256 | 原始版权声明与许可证 | 仓库内许可证全文 |
| --- | --- | --- | --- | --- |
| **librime**<br>离线拼音转换、九键代数切分与本地用户词典事务管理 | `https://github.com/rime/librime` | 提交 `940d92c2ae9311928c9fcce9ea0e110f00ba2557`（v1.18.0） | `Copyright RIME Developers`<br>`BSD-3-Clause` | [librime-BSD-3-Clause.txt](licenses/librime-BSD-3-Clause.txt) |
| **Boost（仅头文件子集）**<br>`librime` 使用的算法、正则、信号与范围头文件 | `https://github.com/boostorg/boost` | `boost-1.92.0-cmake.tar.xz`<br>SHA-256 `9bed76128d4e46755dbe818487788c6fceb6f72b378f4daa49b7e1e600d9088d` | Boost 各子库作者<br>`BSL-1.0` | [boost-BSL-1.0.txt](licenses/boost-BSL-1.0.txt) |
| **yaml-cpp**<br>Rime 方案与词表 YAML 解析 | `https://github.com/jbeder/yaml-cpp` | 提交 `56e3bb550c91fd7005566f19c079cb7a503223cf` | `Copyright (c) 2008-2015 Jesse Beder`<br>`MIT` | [yaml-cpp-MIT.txt](licenses/yaml-cpp-MIT.txt) |
| **LevelDB**<br>普通会话本地个人词频存储引擎 | `https://github.com/google/leveldb` | 提交 `bb74ef739973a70ca9f0d90788a1da89b788c0ad` | `Copyright (c) 2011 The LevelDB Authors`<br>`BSD-3-Clause` | [leveldb-BSD-3-Clause.txt](licenses/leveldb-BSD-3-Clause.txt) |
| **marisa-trie**<br>预编译词表与音节棱镜前缀树存储 | `https://github.com/s-yata/marisa-trie` | 提交 `3e87d53b78e15f2f43783d5e376561a8c9722051`<br>归档 SHA-256 `c24516edc43be8049ef4e23e50a574d4670036fe3595c49c0f01d4d87ce58f57` | `Copyright (c) 2010-2012 Susumu Yata`<br>`BSD-2-Clause OR LGPL-2.1-or-later`（SuKey 选用 `BSD-2-Clause` 条款组合） | [marisa-trie-BSD-2-Clause-and-LGPL-2.1.txt](licenses/marisa-trie-BSD-2-Clause-and-LGPL-2.1.txt) |
| **OpenCC（核心库）**<br>为 `librime` 提供简繁转换，随包词典见下表 | `https://github.com/BYVoid/OpenCC` | 提交 `025f371dc76b598d77384fbdab90c937471844d8`<br>归档 SHA-256 `8b27931630abab1136b7c3ee920e4a95e78cb84a3cab4670198172bc82104844` | `Copyright 2010-2020 Carbo Kuo and contributors`<br>`Apache-2.0` | [opencc-Apache-2.0.txt](licenses/opencc-Apache-2.0.txt) |

## 3. OpenCC 简繁转换词典

下列源文件来自上述锁定版本的 [OpenCC 词典目录](https://github.com/BYVoid/OpenCC/tree/025f371dc76b598d77384fbdab90c937471844d8/data/dictionary)，文件头均声明 [Apache-2.0](licenses/opencc-Apache-2.0.txt)。作者见上游 [AUTHORS](https://github.com/BYVoid/OpenCC/blob/025f371dc76b598d77384fbdab90c937471844d8/AUTHORS)。兼容汉字表的文件头还注明数据源为 UnicodeData.txt。

| 源文件 | 用途 | 源文件 SHA-256 |
| --- | --- | --- |
| `STPhrases.txt` | 词组简转繁 | `f6eab5e5c6dd7640597878d3dfc6599ee1279d2bc91561eadd8e114194e2925a` |
| `STCharacters.txt` | 单字简转繁 | `a0ca1601c70648cf48b33c3c6210ccbecc5c7eead4b4c3daf76587ba2c03582b` |
| `CJK_Compatibility_Ideographs.txt` | 兼容汉字规范化 | `663cc10b7de7c7cee3ff9df1ee963977d6c26c00b23f8fe670fab481283ed4f9` |

构建时由 [词典编译器](android/app/src/main/cpp/sukey_dict_compiler.cpp) 将原始词条转换为同名 `.ocd2` 文件，不修改源文件。三个词典与 SuKey 生成的 `sukey_s2t.json` 一起存入 APK 的 `assets/rime/opencc/`。应用内可在“设置 → 开源声明”查看授权摘要。

## 4. 项目许可证声明

根目录 [LICENSE](LICENSE) 是 Free Software Foundation 发布的 [GNU GPLv3 官方纯文本](https://www.gnu.org/licenses/gpl-3.0.txt)的逐字副本，用于声明 SuKey 自有代码的开源授权。
