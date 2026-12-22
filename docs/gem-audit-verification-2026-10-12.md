# 宝石日志与 CoreProtect 验证 — 2026-10-12

后续公开历史实现已生成同版本的新 jar，最新产物与验证结果见 [公开历史验证](public-history-verification-2026-10-12.md)；下列 hash 与测试数保留为本轮最初日志接入的历史证据。

## Task

- 请求：完善散落、拾取、逃逸的日志，并可选接入 CoreProtect。
- 风险：R3，涉及宝石托管流程、世界表示和历史持久化。
- 用户可见变化：成功操作可在 `/rg history` 查询；CoreProtect 接收实体方块变化或显示位置交互。

## Change Summary

- 历史记录包含时间、宝石 key、实例 UUID、世界和方块坐标。拾取、玩家掉落和手动散落保留相关玩家／发起者身份。
- 散落在实际落位后记录，随机重试携带原始原因与玩家身份；全量散落保留已放置宝石的原坐标。
- 拾取仅在事件未取消且背包接收宝石后记录；成功后由插件移除原表示，并取消原版破坏以防 CoreProtect 重复记录。
- 逃逸记录原、新坐标及 local/global_fallback 模式，独立于广播开关。
- CoreProtect getAPI() 经提供方 ClassLoader 反射解析，每次操作重新解析提供方；缺席、停用、API 关闭、不兼容、异常及拒绝记录均不阻断宝石流转。
- block 模式记录实际方块状态；proximity_display 模式记录坐标交互，避免伪造可回滚的宝石方块。显示刷新及重载渲染不记录新移动。

## Files Touched

- `src/main/kotlin/org/cubexmc/integration/CoreProtectBridge.kt`：可选 API 连接、快照记录、失败提示。
- `src/main/kotlin/org/cubexmc/manager/GemPlacementContext.kt`：跨调度与重试的操作原因和身份快照。
- `manager/{HistoryLogger,GemManager,GemPlacementManager,GemPresentationManager,GemScatterService}.kt`：历史与世界记录的接入点。
- `commands/CloudCommandManager.kt`、`commands/registrar/AdminCommandsRegistrar.kt`：两条命令路径传递散落发起者。
- `listeners/GemPlaceListener.kt`：说明插件完成拾取后取消原版事件的语义。
- `src/main/resources/plugin.yml`、`lang/{zh_CN,en_US}.yml`：可选加载顺序与新历史模板。
- CoreProtect 桥、散落／逃逸记录、拾取、历史分页和展示方式的测试；测试 API 合约只存在于 test 源集。
- 中英文 README、agent project profile：查询方法、兼容边界、回滚与实服验证说明。

## Verification

- `.\gradlew.bat :RuleGems:compileKotlin --no-daemon`：通过。
- `.\gradlew.bat :RuleGems:test --tests '*CoreProtectBridgeTest' --tests '*GemPlacementLoggingTest' --tests '*HistoryLoggerTest' --tests '*GemManagerEscapeIntegrationTest' --tests '*GemPresentationManagerTest' --tests '*GemScatterServiceTest' :RuleGems:detekt --no-daemon`：27 项测试及静态检查通过。
- `.\gradlew.bat :RuleGems:detekt :RuleGems:build :RuleGems:jarGate --no-daemon`：543 项测试，0 失败，0 错误，0 跳过；静态检查、完整构建、JaCoCo 报告及 jar 门禁通过。
- jarGate：EMBEDDED；未重定位 Kotlin 0，kotlin-reflect 实现 0，自有和共享类字节码 major 61。
- 部署 jar 检查：`net/coreprotect/` 条目 0；`softdepend` 包含 CoreProtect，无硬依赖。
- `git diff --check -- RuleGems`：通过。
- 产物：`build/libs/RuleGems-1.1.0.jar`。
- SHA-256：`7E920DE67F745C9070C8A433A7B8B48EF181BF7A94E419282F91B0F84AFF0E6D`。

## Manual Regression Scope

尚未在实服运行，仍需验证：

1. 在 block 模式中散落、挖取、局部逃逸和全局重新散落；确认 `/rg history` 的 UUID 与坐标、`/co i` 的实际记录与玩家身份，且拾取不重复。
2. 开启 proximity_display，确认拾取正常，`/co lookup t:1d r:10 a:click` 能查到空气坐标交互，显示显隐和 `/rg reload` 不产生新的散落记录。
3. 分别验证死亡、下线、丢弃、走失回收，以及领地保护中拾取；特别检查成功后取消原版 BlockBreakEvent 的客户端表现及其他监听器兼容性。
4. 移除／停用 CoreProtect 或关闭其 API，确认宝石仍流转且自身历史保留；磁盘不可写时检查 HistoryLogger 控制台提示。

## Documentation Sync

中英文 README 已补查询方法、原因与模式字段、CoreProtect 可选接入、旧记录不可追补和方块回滚不恢复宝石归属的限制。未新增配置、命令或权限，也未改变宝石存储 schema、Java 17 或 Spigot 1.16.5 编译基线。

## Residual Risk

自动化使用 CoreProtect 7/13 API 形状的测试合约，未替代真实 CoreProtect 的数据库写入、查询和多插件事件顺序验证。服务器上的旧 jar 未替换，未启动／重启服务器。Folia 支持声明保持现状。
