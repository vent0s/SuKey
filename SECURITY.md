# 安全报告

当前处于 Pre-alpha，尚无发布版本。安全评估覆盖仓库内容、后续构建链和输入法处理的本地数据。涉及输入泄露、权限越界、恶意词库或依赖问题时，请先私下联系维护者。

1. 仓库已启用 GitHub 私密漏洞报告。请使用 [Report a vulnerability](https://github.com/vent0s/SuKey/security/advisories/new) 提交。
2. 若入口不可用，备用安全邮箱为 TBD。可在公开 Issue 仅请求建立私密联系方式，不附漏洞细节。建立私密渠道后再提供报告。
3. 说明受影响的提交或版本、系统、前置条件、最小复现步骤及可能影响。只使用合成输入，移除账号、令牌、日志中的文本和真实词库。

维护者应先确认收到，私下复现并评估影响，再协调修复、验证与披露时间。公开说明应去除个人信息。正式发布前需确认可用的私密渠道及支持版本范围。

## 发现敏感内容

立即停止提交或推送，私下报告文件类别、位置和影响范围，避免复制原值。若凭据已经公开，先撤销或轮换，再检查历史提交、标签、分叉、日志和构建产物。删除最新版本中的文件无法移除旧提交。历史清理需仓库所有者授权并与贡献者协调。参见 [GitHub 清理指南](https://docs.github.com/en/authentication/keeping-your-account-and-data-secure/removing-sensitive-data-from-a-repository)。
