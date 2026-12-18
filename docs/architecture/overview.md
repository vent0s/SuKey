# 从按键到上屏

[离线交互手册](../visual/architecture.html) · [验收用例](../product/requirements.md) · [决策记录](../decisions/README.md)

当前处于 **Phase 1（双布局离线键盘与设置向导已落地，待飞行模式真机收官冒烟）**。依据 [ADR 0003](../decisions/0003-android-route-and-engine.md)，Android 应用包名为 `org.sukey.ime`，使用 Kotlin + Gradle + CMake/JNI 接入 `librime`、构建期预编译的 `rime-pinyin-simp` 与 OpenCC `s2t` 词组级简繁词典，五个职责包集中在同一应用模块内。

## 一次输入由谁负责

| 职责 | 拆开的理由与工作 | 禁止跨越的边界 |
| --- | --- | --- |
| 系统接入 `ime` | [InputMethodService](https://developer.android.com/develop/ui/views/touch-and-input/creating-input-method) 管理输入框生命周期，读取场景，检查当前连接并通过 InputConnection 上屏 | 不排序，不持有跨输入框的拼写状态 |
| 键盘与候选栏 `keyboard` | 26 键、九键与英文布局共享选词和回删操作。按键产生意图，候选条显示当前结果 | 不直接写入编辑器、词库或日志 |
| 输入会话 `session` | 维护当前拼写、音节选择、候选版本与学习许可，处理取消、回删和陈旧结果 | 不保存历史，不感知特定引擎的私有句柄 |
| 引擎接入 `engine` | 隔离输入方案、词库加载、转换、排序与可控的学习行为。验证能力后只接入选定实现 | 不操作 Android 视图，不私自联网或在禁止学习时写词频 |
| 偏好与个人数据 `settings` | 给用户提供布局切换、学习开关和彻底清除入口。引擎自管的用户库也在清除范围 | 不复制原始会话，不把个人数据打进安装包 |

## 用“你好”检查边界

1. 获得焦点时，系统接入识别输入类型和禁止学习标志，建立新会话。密码场景走直接输入，跳过转换与学习。
2. 键盘传入 `nihao` 或九键序列 `64426`。会话保留待确认串，九键由 `session` 音节表与 `librime` 双模代数棱镜协作支持 `64` 在 `ni` 和 `mi` 间筛选锁定与回删重选。
3. 引擎据本地方案与词库返回候选。会话核对输入框和拼写版本，过时的结果丢弃。候选栏只展示有效快照。
4. 用户点选“你好”。会话校验候选，系统接入再确认当前连接并提交一次。连接失效时取消，不向新输入框重试。
5. 上屏成功后才确认学习事务。普通框且已开启学习才使用挂载用户词库的会话，并在 `InputConnection.commitText` 失败或焦点过期时立即调用 `librime` 事务回滚；禁止学习场景与关闭学习开关时路由至 `enable_user_dict: false` 的纯净伴生方案（既不写也不读个人词频）。
6. 切换输入框、取消或结束输入时使旧请求失效，清除暂存串、候选和上下文。无个性化场景仍可使用通用词库。详见[隐私约定](../../PRIVACY.md)。

## 现在去哪里找文件

| 位置 | 内容 |
| --- | --- |
| [产品](../product/vision.md) · [调研](../research/upstream-evaluation.md) | 用户目标、验收条件、选型证据 |
| [架构](overview.md) · [决策](../decisions/README.md) · [可视化手册](../visual/architecture.html) | 职责、取舍和可交互示意。手册为长期维护的文本源文件 |
| [许可](../legal/licensing.md) · [第三方声明](../../THIRD_PARTY_NOTICES.md) | 引入规则与实际分发清单 |
| `.github/ISSUE_TEMPLATE/` | 使用合成数据的反馈模板 |

## 当前工程与按需创建的目录

已落地单模块五职责包实现与词表目录；`assets/layouts/`、`androidTest/` 与 `artwork/` 保持在首次有真实文件时再创建。

```text
android/app/src/
  main/
    AndroidManifest.xml         零权限申请、allowBackup="false"、系统输入法服务与桌面设置入口
    cpp/                        薄 JNI 桥接（含单条删本地词与简繁开关）及宿主机 Rime/OpenCC 预编译器
    java/org/sukey/ime/         Kotlin 代码，按五项职责分包
      ime/                      输入框生命周期、预编译资产部署、光标编辑与上屏
      keyboard/                 双主题 26 键/九键视图、上滑数符、长按删词气泡与符号/Emoji 中心
      session/                  拼写、九键音节筛选锁定、简繁/子面板状态、选词版本与回滚控制
      engine/                   librime 薄桥接、OpenCC 简繁控制与普通/无痕双态方案隔离
      settings/                 三步离线向导、短缓冲按键音效/无权限触感、无备份偏好与彻底清除入口
    res/                        字符串、纯 XML 矢量图标、输入法子类型与全排除备份规则
    assets/layouts/             随包的可读键位定义（待按需外置）
    assets/schemas/             自有 GPL-3.0-only 全拼、九键及无痕伴生方案源文件（接入 OpenCC s2t）
  test/                         加载真实原生 librime + OpenCC 的 CS-01/02/06 与 KS-01 自动化回归
  androidTest/                  输入框、权限、离线与兼容性设备验证（待按需创建）
data/dictionaries/pinyin-simp/  Apache-2.0 词表纯文本源文件、许可证与来源清单
licenses/                       随包编译的第三方 C++ 组件完整许可证原文
artwork/                        原创且可编辑的设计源稿（待按需创建）
```

**归档示例**　修改九键按键位置找 `layouts/`，修改歧义选择找 `session/`，候选顺序异常先固定方案与词库再查 `engine/`。主题色进 `res/`。仅在需要原生桥接时加入 `main/cpp/`。

一份资产只保留一处权威源文件。可重建词库、模型转换结果与导出图片进构建目录，需要打包时从构建产物接入。离线首启所需数据必须随包可用。原始资产和运行时分发物分别核查授权。个人数据留在设备私有空间，评审截图、视频和草稿放系统临时目录或 `.review/`，用后清理。
