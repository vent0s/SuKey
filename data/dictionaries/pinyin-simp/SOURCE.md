# rime-pinyin-simp 词表来源与授权清单

- **上游仓库**：`https://github.com/rime/rime-pinyin-simp`
- **锁定提交**：`0c6861ef7420ee780270ca6d993d18d4101049d0`（源码归档 `.tar.gz` SHA-256：`46f37114a7929ecc01003a236803c8b1e5198382e6a21f83fae036604a6b08bf`）
- **原始上游来源**：Android Open Source Project `platform/packages/inputmethods/PinyinIME.git`
- **许可证**：`Apache-2.0`（见同目录 [LICENSE](LICENSE)，与 SuKey 自有代码的 `GPL-3.0-only` 兼容）

## 目录文件与校验值

| 文件 | 字节大小 | SHA-256 | 本地修改状态 |
| --- | --- | --- | --- |
| `LICENSE` | 11,358 | `cfc7749b96f63bd31c3c42b5c471bf756814053e847c10f3eb003417bc523d30` | 原样保留，未修改 |
| `pinyin_simp.dict.yaml` | 1,266,216 | `e341598343a0f0f2035bb1aafc34a7f3bb7887deeecb3f60796262aaa2983e6b` | 原样保留，未修改 |

## 构建接入说明

本目录仅保留上游词表纯文本源文件，不提交可重新生成的二进制词典。构建 Android 安装包与运行引擎测试前，由构建脚本调用宿主机 `sukey_dict_compiler` 结合 `android/app/src/main/assets/schemas/` 下的 SuKey 自有全拼与九键方案，在 `android/app/build/generated/rimeAssets/rime/build/` 下预编译产出 `pinyin_simp.table.bin`、`sukey_pinyin.prism.bin`、`sukey_t9_pinyin.prism.bin` 与 `pinyin_simp.reverse.bin` 并随包打入 `assets/rime/`。
