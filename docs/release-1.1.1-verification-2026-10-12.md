# RuleGems 1.1.1 版本验证 — 2026-10-12

## Task

- 请求：将版本号更新为 1.1.1。
- 风险类别：R4（按项目版本／产物验证矩阵）；本次只更新版本元数据与文档。

## Change Summary

- `build.gradle.kts` 与 `src/main/resources/plugin.yml` 同步为 1.1.1。
- 中英文 README 标明当前版本；CHANGELOG 将已实现的待发布内容归入 1.1.1，补充宝石日志、CoreProtect 与延迟公开历史说明。
- 原有 1.1.0 的验证记录保留历史版本、测试数与 hash，不改写成新产物证据。

## Verification

- `.\gradlew.bat :RuleGems:clean :RuleGems:detekt :RuleGems:build :RuleGems:jarGate --no-daemon`：通过。
- 557 项测试，0 失败、0 错误、0 跳过；静态检查、完整构建及部署门禁通过。
- 检查最终 jar 内 `plugin.yml`：`version: 1.1.1`。
- EMBEDDED 打包，自有／共享字节码 major 61，未重定位 Kotlin 0，kotlin-reflect 实现 0。
- `git diff --check -- RuleGems`：通过。
- 部署产物：`build/libs/RuleGems-1.1.1.jar`。
- SHA-256：`FCCB57E6DDBE6C546ADA15D60D559A6F90FAE0278DCC74F999BEF89715D7A0CE`。

## Manual Regression Scope / Residual Risk

未在实服安装、启动或验证回滚，未创建发布标签或推送。此前日志和公开历史的实服验收范围见 [公开历史验证](public-history-verification-2026-10-12.md)。编译基线、依赖与兼容性声明未变。
