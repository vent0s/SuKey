# 参与素键

当前最需要三类贡献：可复现的输入案例、上游代码和授权线索、能被新读者看懂的架构说明。本地可通过 `node tools/gradle.mjs` 运行 Android 引擎骨架单元测试与调试包构建。

## 提交一个有用的案例

用虚构文本描述设备与系统、键盘布局、网络状态、学习开关、按键序列、期望和实际候选。比如九键输入 `64426`，期望能选出“你好”，记录实际首屏结果和多按了几次键。将干净词库与个性化结果分开。

请删去账号、联系人、剪贴板和真实聊天内容。遇到潜在泄露或漏洞，请走[私下报告流程](SECURITY.md)。

## 修改仓库

1. 先看[范围与验收](docs/product/requirements.md)和[当前决策](docs/decisions/README.md)。引擎更换、大依赖、权限调整先讨论，记录替代方案和成本。
2. 一次改动解决一个问题。自有源码按[许可管理](docs/legal/licensing.md)标识，复用上游时附固定版本、文件清单与授权证据。优先将通用修复回馈上游。
3. 更新受影响的文档。评审用截图、录屏、日志和导出文件留在仓库外，确有需要可暂放 `.review/`，用完清理。保留可编辑的正式源文件。
4. 提交前查看 `git status --short --branch` 和 `git diff --check`，暂存后执行 `git diff --cached --check`。在变更说明列出测试步骤、结果以及未验证的设备或场景。

## 公开前的隐私检查

请使用公开署名和 [GitHub noreply 地址](https://docs.github.com/en/account-and-profile/reference/email-addresses-reference)。在本地私下核对作者、提交者和共同作者，尤其留意编辑器或环境变量覆盖的身份。普通邮箱会触发审计。如需设置身份，只修改当前仓库的 Git 配置。

先审阅 `.githooks/` 和 `tools/audit.mjs`。若仓库没有其他钩子，可在根目录执行 `git config --local core.hooksPath .githooks`。已有钩子请手动整合，避免覆盖。该设置只对当前克隆有效。切换到不受信任的分支前应注意，钩子会运行工作树中的代码。

| 时机 | 检查命令 | 范围 |
| --- | --- | --- |
| 选文件前 | `node tools/audit.mjs worktree` | 所有跟踪文件和未忽略的新文件 |
| 显式暂存后 | `node tools/audit.mjs staged` | 完整 Git 索引中的实际内容与本次提交身份 |
| 提交时 | `pre-commit` 和 `commit-msg` 钩子 | 暂存检查与提交说明，含共同作者等尾注 |
| 推送前 | `node tools/audit.mjs history` | 当前 HEAD 可达的文件、路径与提交元数据。另由 `pre-push` 核查实际推送的分支、标签和历史 |

使用完整克隆和 Node.js 22 或更新版本。发现风险时只报告类别、位置或对象编号。扫描不能完成、出现二进制、非 UTF-8 或非普通文件时，先暂停并人工评估。大规模数据或必要的二进制资产需另行制定审查方式。不要跳过检查。

**人工复核每个待发布文件及差异。** 查看文件名、代码注释、隐藏字段、链接参数、示例、工作流、测试夹具和开发记录。移除真实输入、联系人、设备标识、个人路径、内部服务地址、凭据与可关联到个人的上下文。示例只用合成数据。自动检查只能识别部分格式，无法判断一段自然语言是否来自真实聊天。涉及上游署名时保留原文，先解决授权与公开范围问题。

## 免费持续集成

公开仓库的主分支、面向主分支的拉取请求及手动运行会触发 [SuKey checks](.github/workflows/ci.yml)。工作流限用标准 Linux 运行器及只读仓库内容权限，不安装依赖、不上传构建产物、不部署。外部贡献者的工作流需要维护者先审查。CI 在上传后运行，无法替代本地检查。

本地执行 `node tools/audit.test.mjs` 回归审计规则，执行 `node tools/check-docs.mjs` 验证许可证、文档链接与手册脚本。测试只在隔离的临时仓库中生成合成样本。

## 检查离线手册

从文件管理器打开 [architecture.html](docs/visual/architecture.html)，断网检查导航、前后翻页、键盘焦点和窄屏。用同一组按键切换普通框、禁止学习和密码框，确认结论与[隐私约定](PRIVACY.md)一致。

如果本地已安装仓库使用的 `visual-arch-docs` 技能，还可在根目录执行下列静态检查。技能属于维护工具，浏览手册无需安装它。

```sh
node .agents/skills/visual-arch-docs/scripts/verify_static_docs.mjs docs/visual
```
