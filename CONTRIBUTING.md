# 参与素键

当前最需要三类贡献：可复现的输入案例、上游代码和授权线索、能被新读者看懂的架构说明。项目尚无 Android 构建命令。

## 提交一个有用的案例

用虚构文本描述设备与系统、键盘布局、网络状态、学习开关、按键序列、期望和实际候选。比如九键输入 `64426`，期望能选出“你好”，记录实际首屏结果和多按了几次键。将干净词库与个性化结果分开。

请删去账号、联系人、剪贴板和真实聊天内容。遇到潜在泄露或漏洞，请走[私下报告流程](SECURITY.md)。

## 修改仓库

1. 先看[范围与验收](docs/product/requirements.md)和[当前决策](docs/decisions/README.md)。引擎更换、大依赖、权限调整先讨论，记录替代方案和成本。
2. 一次改动解决一个问题。自有源码按[许可管理](docs/legal/licensing.md)标识，复用上游时附固定版本、文件清单与授权证据。优先将通用修复回馈上游。
3. 更新受影响的文档。评审用截图、录屏、日志和导出文件留在仓库外，确有需要可暂放 `.review/`，用完清理。保留可编辑的正式源文件。
4. 提交前查看 `git status --short --branch` 和 `git diff --check`，暂存后执行 `git diff --cached --check`。在变更说明列出测试步骤、结果以及未验证的设备或场景。

## 检查离线手册

从文件管理器打开 [architecture.html](docs/visual/architecture.html)，断网检查导航、前后翻页、键盘焦点和窄屏。用同一组按键切换普通框、禁止学习和密码框，确认结论与[隐私约定](PRIVACY.md)一致。

如果本地已安装仓库使用的 `visual-arch-docs` 技能，还可在根目录执行下列静态检查。技能属于维护工具，浏览手册无需安装它。

```sh
node .agents/skills/visual-arch-docs/scripts/verify_static_docs.mjs docs/visual
```
