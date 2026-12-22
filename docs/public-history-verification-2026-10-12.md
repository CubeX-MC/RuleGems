# 玩家公开历史验证 — 2026-10-12

本报告对应版本号调整之前的构建；当前 1.1.1 产物与版本验证见 [1.1.1 验证](release-1.1.1-verification-2026-10-12.md)。以下原版本与 hash 保留为历史证据。

## Task

- 请求：为公开 history 增加延迟与各活动 full / hide_coordinates / hidden 显示方式。
- 风险：R3，新增历史持久化格式、公开信息边界与命令权限；共享默认值合并扩展为 R2。
- 用户可见变化：授权玩家可查询延迟公开历史，管理员继续查看完整即时审计。

## Change Summary

- `history.public.delay` 默认 24h；每种活动按显式名单配置，缺项默认不公开。
- `rulegems.history.public` 默认 false；`rulegems.history.audit` 默认 OP，由 `rulegems.admin` 聚合。保留旧管理员查询行为；审计权限单独授予不扩展到其他管理命令。
- 在历史保存时将坐标分离为独立字段。完整 `.log` 写入成功后追加 schema 1 的 `.jsonl`；公开查询不解析旧日志文字。
- 按延迟、活动类型、玩家身份过滤后分页和计数。隐藏位置包含世界名及原／新坐标；未知／损坏格式只跳过，不退回原始文字。
- 在异步结果发送前复查权限与公开策略，避免查询期间撤权或修改策略后继续发送旧结果。
- Cloud、Bukkit fallback、帮助、补全和中英文资源同步。
- 为共享 `YamlDefaults` 增加 `preserveExistingSections(...)`，保护已有活动名单，避免默认合并重新公开删掉的活动。

## Files Touched

- `src/main/kotlin/org/cubexmc/manager/{PublicHistoryPolicy,HistoryRecord,HistoryFileReader}.kt`：策略解析、结构化字段及分页读取。
- `src/main/java/org/cubexmc/manager/{HistoryLogger,GameplayConfig}.kt`：双格式写入及原子发布策略引用。
- `commands/sub/HistorySubCommand.kt` 与相关 registrar、Bukkit fallback：权限和查询路径。
- `src/main/resources/{config,plugin}.yml` 与两份语言文件：默认值、权限和公开视图提示。
- `update/ConfigUpdater.kt`、共享配置模块的 options/merger：显式名单升级保护。
- 公开历史读取、配置、访问边界、帮助、补全、资源和默认合并测试。
- 中英文 README、`MODULES.md` 的新 API 说明、agent project profile。

## Verification

- 针对性命令：`.\gradlew.bat :RuleGems:test --tests '*PublicHistory*Test' --tests '*History*Test' --tests '*RuleGemsPresentationResourcesTest' --tests '*CloudCommandManagerTest' :modules:cubex-config:test :RuleGems:detekt --no-daemon`：通过。
- 最终命令：`.\gradlew.bat :RuleGems:clean :RuleGems:detekt :RuleGems:build :RuleGems:jarGate :modules:cubex-config:test --no-daemon`：通过。
- RuleGems：557 项测试，0 失败、0 错误、0 跳过；共享配置模块：23 项测试，0 失败、0 错误、0 跳过。
- 门禁：EMBEDDED，自有／共享字节码 major 61，未重定位 Kotlin 0，kotlin-reflect 实现 0。
- jar 检查：配置包含 24h 与各活动默认模式，plugin.yml 包含两项历史权限；未打包 CoreProtect API 或服务器提供的 Gson。
- `git diff --check -- RuleGems modules/cubex-config MODULES.md`：通过。
- 产物：`build/libs/RuleGems-1.1.0.jar`。
- SHA-256：`A8AEDA222EFD50909D0D1970C5208605CA4D5C3E618342C83422F628EA50EEEC`。
- 编译有原有空值判断／弃用 API 提示；未增强平台支持声明。

## Manual Regression Scope

未部署或重启实服，仍需检查：

1. 给普通玩家只授予 `rulegems.history.public`，确认 `/rg history`、帮助及补全可用，传送／管理命令仍不可执行。
2. 分别以 public、audit、原有 admin 账号查询同一批记录；public 按延迟和模式过滤，audit/admin 立即完整显示。
3. 修改 delay 与活动模式后执行 `/rg reload`，包括空活动名单、删掉活动、无效值和查询期间规则变化。
4. 升级前的 `.log` 仍可供管理员查询，新玩家公开记录只来自升级后的 `.jsonl`；同时备份两种文件。
5. 核对服务器实际权限后端及 CoreProtect 查询授权。CoreProtect 的独立查询接口不受本公开策略控制。

## Documentation Sync

中英文 README 已列配置示例、两种权限的优先级、查询过滤、旧格式兼容、备份与降级行为。默认配置与语言键同步；保留 config-version 3，未改宝石 YAML/SQLite schema 或编译基线。

## Residual Risk

自动化覆盖策略、记录、权限与查询时序，但未替代真实服务器的权限后端及 Cloud/Bukkit 运行验收。全历史查询仍扫描文件；未作真实大服性能认证。`full` 可以公开仍有效的位置，应由服主明确选择。
