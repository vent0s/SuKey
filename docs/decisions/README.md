# 架构决策记录（ADR）

| 编号 | 议题 | 状态 |
| --- | --- | --- |
| [0001](0001-android-first.md) | 先在 Android 验证离线输入，延后引擎选型 | 已接受 |
| [0002](0002-self-hosted-prediction.md) | 本机增强联想成本过高时，允许用户自托管服务 | 提议 |
| [0003](0003-android-route-and-engine.md) | 采用自研 Android 前端与薄桥接接入 librime 及袖珍拼音基线 | 已接受 |
| [0004](0004-neural-handwriting-route.md) | 神经网络轨迹手写输入：Phase 1 暂缓，Phase 2 支持自托管推理过渡并收敛至 3–10 MB 端侧离线 | 提议 |

[ADR 0003](0003-android-route-and-engine.md) 已获确认，Phase 0 收官并进入 Phase 1（按方案 C1 创建最小 Android 工程骨架并接入 `librime` 与 `rime-pinyin-simp`）。

## 如何记录

遇到引擎绑定、数据持久化、联网权限、跨平台拆分或难以逆转的依赖选择时，新增 `NNNN-short-title.md`。记录日期、状态、问题、选项和证据、决定及后果、验收与重新评估条件。用“提议”“已接受”“已否决”“已取代”标记。新决策取代旧决策时双向链接，保留历史理由。
