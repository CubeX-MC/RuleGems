# RuleGems 旧配置语法退出策略与实服证据清单（2026-10-18）

> 任务：task-4 / `RGEMS-D01`（旧语法退出取舍）+ `RGEMS-V01`（实服证据清单），根 `PLAN.md` §5.3。
> 范围：**只做文档与声明对齐**，不修改玩法行为代码、不删除任何现有兼容、不勾选实服项。
> 工作树中 `RuleGems/` 已有大量未提交 WIP；本记录只新增本文件，不改其 README/CHANGELOG/源码。

## 0. 核对到的当前事实（源码/资源为准）

| 项 | 事实 | 依据 |
|---|---|---|
| 版本 | `1.1.1` | `build.gradle.kts`、`src/main/resources/plugin.yml` |
| 版本键 | `config-version: 3`、`lang-version: 3` | `src/main/resources/config.yml`、`lang/{zh_CN,en_US}.yml` |
| 兼容级别 | **C1：备份优先 + 粗兼容 + 明确警告**，不做复杂自动迁移器 | `PLAN.md` §5.3；`README.md` §已知边界 |
| 旧语法检测 | `GemDefinitionParser.detectLegacySyntax()` 扫描 `config.yml`、`redeem_all`、`gems/`、`powers/`；命中项形如 `template -> base`、`vault_group/vault_groups/permission_group -> permission_groups`、`gem root power fields outside power`、`redeem_requirements map ingredient list` | `manager/GemDefinitionParser.kt:60-72,494-551` |
| 检测后的动作 | `ConfigManager.backupLegacyConfigIfNeeded()`：先创建 `backups/config-optimization-<唯一标识>/`，再 WARNING：`Detected legacy RuleGems configuration syntax: ... Please migrate to power.base, power.permission_groups, and recipe-style redeem_requirements; future version may remove this compatibility.` | `manager/ConfigManager.kt:275-290`、`update/BackupHelper.kt` |
| 逐点警告 | 根级 power 字段、`vault_group*`、`permission_group`、`template` 等在使用点另有 `future version may remove this compatibility` 提示（英文日志） | `GemDefinitionParser.kt:461-475,571-577,768-775` |
| 粗兼容读取 | `RedeemRecipe.legacy(...)`、`requires_any`/`requires_count`/`requires_count_from`、map ingredient list 仍被接受并解析 | `model/RedeemRequirements.kt`、`model/RedeemRecipe.kt`、`GemDefinitionParser.kt:292-312` |
| 是否已在 `/rg doctor` 暴露 | 否：`detectLegacySyntax` 只在启动/重载时告警，不进入 `RuleGemsDoctor` | `manager/RuleGemsDoctor.kt`（无 legacy 检测调用） |
| 实服状态 | 当前 WIP 的自动化验证为 557 项测试 + 1.1.1 产物记录；**未在实服安装/启动/验证回滚** | `docs/release-1.1.1-verification-2026-10-12.md` §Manual Regression Scope |

## 1. `RGEMS-D01` 旧配置语法退出策略

### 1.1 当前大版本的决定

**当前大版本（1.1.x）继续保留全部旧语法兼容**：不删除、不改变解析路径、不提前移除
`template` / 根级 power 字段 / `vault_group*` / `permission_group` / 旧 requirement 写法。
保留现状的理由：两个旧服尚未完成迁移（`PLAN.md` §5.3 的退出前提），且当前兼容级别是
“备份优先 + 粗兼容 + 明确警告”；在没有完成迁移证据前删兼容等于让旧服升级即炸配置。

### 1.2 退出条件（必须全部满足，才允许删兼容）

| # | 条件 | 判定方式（不新增代码即可执行） |
|---|---|---|
| E1 | **两个旧服都完成迁移** | 两份旧服的启动日志中不再出现 `Detected legacy RuleGems configuration syntax`（或该 WARNING 连续一个完整发布周期的每次启动都为空）。需要把两份日志留档 |
| E2 | 迁移发生在**当前大版本内** | 旧服先在 1.1.x 上完成迁移并稳定运行至少一个完整发布周期（含一次重启与一次 `/rg reload`） |
| E3 | 迁移指引已发布 | `docs/` 或服主指南中有本记录 §1.3 的映射表与回退步骤；README 明确“下一大版本将移除” |
| E4 | 移除前有新语法回归 | 迁移后的配置在 `:RuleGems:test` + 真实服跑通：inventory_grants、redeem、appoint/dismiss、历史、reload 全绿（现有测试继续锁住新语法） |
| E5 | 移除动作只发生在**下一个大版本** | 1.x 内不删；在 2.0 的 CHANGELOG/README 中显著标注“removed legacy config syntax”，并给出拒绝反馈样例 |

**本次不执行 E3–E5**：本记录只把策略定稿，删除动作属于未来大版本任务。

### 1.3 迁移指引纲要（写给服主，正式版可扩成 docs）

1. **停服备份**：完整备份 `plugins/RuleGems/`（含 `config.yml`、`gems/`、`powers/`、
   `features/`、`data/`、自定义 SQLite 路径与 `lang/`）。
2. **定位旧写法**：看启动日志里的 `Detected legacy RuleGems configuration syntax: ...`
   与 `backups/config-optimization-<唯一标识>/` 备份目录；两者对照能定位到具体文件/键。
3. **按映射表改写**：
   | 旧写法 | 新写法 |
   |---|---|
   | `template: <名字>` | `base: <名字>` |
   | 根级 `permissions` / `command_allows` / `allowed_commands` / `effects` / `appoints` / `conditions` | 收进 `power:` 段下 |
   | `vault_group` / `vault_groups` / `permission_group` | `permission_groups`（列表） |
   | 旧 requirement 多选一/计数（`requires_any` / `requires_count` / `requires_count_from`） | `redeem_requirements` 的 recipe/ingredient 写法（`any_of` / 多 ingredient） |
   | `redeem_requirements` 里以 map 描述的材料列表 | 新 ingredient 结构（按 `type`/`gem`/`amount` 显式声明） |
4. **应用并验证**：`/rg reload`（失败会保留当前运行配置并报阶段）→ `/rg doctor` 核对宝石数量/
   UUID/归属/委任/剩余次数 → 各玩法入口实测（持有/兑换/委任/历史）。
5. **观察与回退**：保留备份直到至少一次完整重启；回退时停服、恢复匹配的旧 jar 与整个数据目录，
   不要把新状态与旧备份拼接。

### 1.4 移除后的“拒绝反馈方式”（未来大版本行为设计，本次不实现）

删兼容后不得静默忽略旧键（否则服主会以为配置生效）。要求：

- **fail closed**：检测到旧写法即拒绝发布该份配置（启动自禁用或 reload 失败并保留上一份有效配置），
  沿用现有“无效 YAML 阻止发布/失败 reload 保留运行状态”的纪律。
- **可定位**：控制台 ERROR 逐条列出 `文件路径 + 键路径 + 迁移目标 + 文档链接`
  （例如 `gems/foo.yml: template → base`），不能只说 "config invalid"。
- **先备份**：拒绝前仍把旧文件复制到 `backups/config-optimization-<唯一标识>/`，
  保证服主能按备份手工迁移。
- **本地化**：玩家可见反馈走语言文件（现有 `messages.*`），控制台可英文但必须包含完整键路径与目标。
- **不提供半自动猜测**：不做“自动猜比例/自动改名后继续跑”，与 C1 兼容级别一致。

### 1.5 本次不删除任何现有兼容

`RGEMS-D01` 的本次产出只有策略与文档；`template` / `vault_group*` / 根级 power 字段 /
旧 requirement 的解析代码与警告均保持原样（工作树 WIP 也不触碰）。

## 2. `RGEMS-V01` 仍需的实服证据清单（**不勾选**）

当前只有自动化与产物证据：557 项测试、1.1.1 构建与 jarGate 通过（见
`docs/release-1.1.1-verification-2026-10-12.md`）。但它明确“未在实服安装、启动或验证回滚”；
且当前工作树 WIP 与 1.1.1 记录的产物不同，**必须用最终候选 jar 重新记录名称与 SHA-256**。
以下各项均未执行，保持未勾选：

### A. 产物与环境
- [ ] 最终候选 jar 名称 + SHA-256（重新构建，不用 2026-10-12 的旧 hash 代表当前工作树）；
- [ ] Paper 版本、Java 17、Vault 与经济插件（真实 provider）版本、LuckPerms 版本；
- [ ] 原始完整 RuleGems 目录与数据库备份路径。

### B. 真实经济/银行双向小额转账
- [ ] 用真实经济插件对 `transfer:` 小额双向（`name:` / `uuid:` / `bank:` 三种路由）逐笔核对双方余额；
- [ ] 拒付/余额不足 → 不扣款或明确失败，无半条转账；
- [ ] 不确定结果（provider 异常/空响应）→ 进入 `transfer-review`，保护不解除；
- [ ] `/rg transfer-review resolve` 后不重复扣款；同一玩家/来源重试被冻结；
- [ ] 记录每笔操作 UUID、玩家 UUID、前后余额、日志。

### C. 原服数据升级
- [ ] 用旧服数据副本（`gems.yml` 或 SQLite、`data/appoints.yml`、`data/revokes.yml`、
  冷却、历史 `.log`、`transfer-operations.yml`）启动当前 jar；
- [ ] 宝石数量/UUID/归属/限次额度/委任与升级前一致；旧库首次启动正常导入；
- [ ] 存在旧配置语法时：生成 `backups/config-optimization-*`、WARNING 可定位；
- [ ] 损坏数据不被当成空服，启动失败或保留上一状态（按现有设计）；
- [ ] 一次正常重启后数据仍一致。

### D. 权限 / GUI / 玩法入口
- [ ] LuckPerms 与 Vault 两种权限后端下的 grant/revoke；
- [ ] `inventory_grants` 持有/丢失宝石的权限与限次增减；
- [ ] `/rg redeem`、`/rg redeemall`、祭坛放置兑换、长按兑换；
- [ ] `/rg appoint` / `dismiss` / `appointees` 与级联撤销 GUI；
- [ ] `features/rule.yml` 的 `rulegems.rule` / `rulegems.rule.<key>` 门控；
- [ ] `/rg doctor` 输出与实际数据一致。

### E. 历史与 CoreProtect
- [ ] 普通玩家仅 `rulegems.history.public` 时：延迟/`hide_coordinates`/`hidden` 生效，
  传送/管理命令仍被拒；
- [ ] `rulegems.history.audit` 或 admin 立即看到完整坐标与旧 `.log` 记录；
- [ ] 新事件写入 `.jsonl`，旧 `.log` 仍可审计，降级后旧版只读 `.log`；
- [ ] 真实 CoreProtect API 7+：`/co i` 能看到宝石方块/交互记录，拾取不重复记录；
- [ ] 未装/停用/API 关闭/拒绝记录时宝石流转不受阻。

### F. reload 与故障
- [ ] 无效配置/语言/YAML：reload 失败、报告阶段、保留上一份运行配置；
- [ ] 重载期间保存门禁；冷却按设计重启清空（记录为预期）；
- [ ] 保存失败时 `/rg doctor` 暴露最新存储错误、recovery 文件生成；
- [ ] 正常停服/重启后数据、权限、次数一致。

### G. Folia（仅在恢复 Folia 支持声明时需要）
- [ ] 目标 Folia 双区域并发验证：宝石流转、历史、召回/显示、经济路由无线程违规；
- [ ] 通过前 README/plugin.yml 保持“未声明 Folia 支持”（当前 README 已这样写）。

**证据形式**：每项记录日期、jar hash、服务端/依赖版本、执行步骤、前后数据/余额、日志摘录；
自动化结果不能替代上述实服项。完成后再由 Lead 更新根 `PLAN.md` §5.3 的勾选。

## 3. 建议写入根 `PLAN.md` §5.3 的文本（由 Lead 决定是否落地）

```markdown
- [x] **`RGEMS-D01` 旧语法退出取舍（后续大版本）**（2026-10-18 决策）：
      **当前大版本（1.1.x）继续保留全部旧语法兼容，不删任何现有兼容**；
      退出条件 = 两个旧服启动日志在完整发布周期内不再出现 legacy 配置 WARNING，
      且迁移指引/拒绝反馈方案/新语法回归齐备；删除动作只在下一个大版本执行。
      迁移指引纲要、拒绝反馈方式（fail closed + 键路径定位 + 先备份）见
      [退出策略与证据清单](RuleGems/docs/decision-baseline-2026-10-18.md)。
- [ ] **`RGEMS-V01` 本轮升级实服验收**：2026-10-18 已整理仍需证据清单（A 产物/环境、
      B 真实经济双向/拒付/不确定结果、C 原服数据升级、D 权限/GUI、E 历史/CoreProtect、
      F reload/故障、G 仅在恢复 Folia 声明时需要），见
      [退出策略与证据清单](RuleGems/docs/decision-baseline-2026-10-18.md)。**全部未勾选**；
      当前 WIP 需重新构建候选 jar 并记录 SHA-256。
```
