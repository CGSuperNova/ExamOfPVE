# Changelog

All notable changes to this project will be documented in this file.

The format is based on [Keep a Changelog](https://keepachangelog.com/en/1.1.0/),
and this project adheres to [Semantic Versioning](https://semver.org/spec/v2.0.0.html).

## [Unreleased]

## [2.4.1] - 2026-12-15

### Added

- **CrazyEnchantments 兼容（`settings.compatibility`，全部可选、缺省自动补键）**：
  新增 `V241Settings` / `V241ConfigMigrator`（reload 时备份 config.yml 后补齐，幂等）与
  `CompatEntityListener`、`WorldCompatPolicy`。检测不到对应插件时无副作用。
  - **召唤物清除**：考核世界中任何“未被本场追踪的普通生物”（`Mob`）在生成后下一 tick 被移除
    （放在下一 tick 以避开本场考核怪在同 tick 内的追踪注册）；另有每秒清扫兜底、开考清场与
    结束时全量清除，确保狼 / 铁傀儡 / 蜜蜂 / 僵尸 / 末影螨 / 蠹虫不残留、不随世界存档跨场再生。
  - **召唤物伤害拦截**：外部生物对任何目标造成的伤害一律取消，防止其替玩家击杀考核怪、
    推进击杀进度并借 MythicMobs 掉落链刷取怪物币（`block-foreign-damage`）。
  - **蠹虫虫蚀防护**：开考保存并关闭世界 `mobGriefing`（结束还原），从引擎层阻止蠹虫把
    石头 / 圆石 / 石砖 / 深板岩变成虫蚀方块；`EntityChangeBlockEvent` 额外拦截蠹虫（即使它
    是本场考核怪）与未追踪外部生物的改方块，避免“记录后恢复”无法可靠回滚造成不可逆损坏。
- 兼容说明文档 `ExamOfPVE-2.4.1-CrazyEnchantments兼容说明.md`：逐条列出 CrazyEnchantments
  在考核中的破坏性行为、处理方案与残余风险（Sticky Shot 蛛网、Planter/GreenThumb 直接 setType）。
- 新增纯逻辑单测 `V241FeatureTest`（10 项）。

### Changed

- `plugin.yml` 增加 `CrazyEnchantments` 软依赖（仅调整加载顺序，不产生编译期依赖）。
- 版本号 2.4.0 → 2.4.1。

## [2.4.0] - 2026-12-13

### Added

- **R1 开考世界标准化**（`settings.world-preparation`，全部可选）：每次开考（正式/模拟）统一
  设置世界难度为困难、清除上场残留生物（用 `Mob` 判定，保留盔甲架/展示框等装饰，发生在刷怪之前）、
  在应用挑战效果后回满玩家生命（HALF_HEALTH 下回满减半后的上限）。考核世界挖掘不再掉落物品/经验
  （`suppress-block-drops`，即使 `allow-break: true`）。D3 默认结束不还原难度，可配 `restore-difficulty-on-end`。
- **R2 无敌模拟禁币**：模拟考核启用无敌（`god`）时，击杀掉币链路被闸门拦截，无法获得怪物币；
  普通模拟仍按 1/5 掉币，正式考核不受影响。管理员可用 `/exam coin give <玩家> <数量> --force` 覆盖（补偿用）。
- **R3 `/exam coin query <玩家>`**：查询指定玩家怪物币余额（只读，支持在线/缓存离线玩家）。
  D5 默认对全体玩家开放，可用 `settings.coin-query-public: false` 收回为仅管理员。
- **R4 `/exam reset` 场上怪物随机重排**：将存活追踪怪传送到新的随机点，UUID/血量/名称/
  MythicMobs 状态/发光/追踪映射全部保留（不销毁重建），取点用 3×3×2 净空判定排除封闭区域。
  D7 无每场次数上限，仅两次之间 30 秒冷却（`settings.reset.cooldown-seconds`，0=不限制）。
  连续 30 秒未受到任何伤害时，向玩家发送可点击的 `/exam reset` 提示（受击后计时重置）。
- **R5 正式/模拟独立冷却**：单次正式考核结束后 5 分钟内不得再进正式考核，模拟同理，两者互不干扰。
  管理员 `forcestart` 绕过且不写正式冷却；单考核可用 `cooldown-seconds` 覆盖全局。
  冷却写入 `data.yml`（`cooldowns.formal/sim`），重启不绕过。新增 PAPI 变量
  `%examofpve_cooldown_formal%` / `%examofpve_cooldown_sim%`。
- **配置自动迁移**：新增键由 `V240ConfigMigrator` 在 reload 时备份 config.yml 后补齐（幂等），
  即使迁移失败也由 `V240Settings.DEFAULTS` 在运行时兜底；messages.yml 新键靠内置 setDefaults 自动继承。
- 新增纯逻辑单测：`CoinGainPolicy` / `IdleTracker` / `ResetCooldown` / `ClearanceCheck` /
  `CooldownManager`（可注入时钟）/ `V240Settings` / `V240ConfigMigrator` / 单考核冷却覆盖，共 19 项。

## [2.3.4] - 2026-12-12

### Added

- **挑战名称汉化**：`config.yml` 的 `challenges` 节支持自定义显示名，
  新格式为 `id: {name: "中文名", multiplier: 倍率}`。内置 8 个挑战的中文默认名
  （与 messages.yml 同名键一致），`/exam challenges`、`/exam challenge` 切换提示、
  `%examofpve_challenge_name_<id>%`、`%examofpve_selectedchallenges_names%` 均显示中文名。
  **旧配置自动迁移**：旧的 `id: 倍率数字` 写法由 `ChallengeConfigMigrator` 在 reload 时
  备份 config.yml 后升级为新格式；即使迁移失败，解析器也直接兼容旧格式，不影响运行。
- **单场考核进入权限**：考核配置新增 `permission`（权限节点）与
  `permission-description`（权限介绍）。玩家进入时校验，无权限则拒绝，
  提示**优先显示 permission-description，未配置才显示权限节点名**，避免暴露内部节点。
  `/exam forcestart` 管理员强制进入绕过校验；缺省无 permission 的考核行为不变。

### Changed

- TrMenu 全部菜单的 `%examofpve_multiplier%` 改为 `%examofpve_current_multiplier%`
  （当前已选挑战的最终倍率，未进入考核也可用）——6 处。

## [2.3.3] - 2026-12-11

### Changed

- **data.yml 落盘改为脏标记 + 定时批量写入**：此前每次怪物币变动（击杀掉落）都同步全量写
  `data.yml`，高频杀怪时造成大量磁盘 IO。现在所有数据修改只打脏标记，由主线程定时任务按
  `settings.data-save-interval-seconds`（默认 30 秒，5~600 可配）批量写回；写失败保留标记下周期重试。
  `/exam reload` 与关服时无条件强制写回一次，不丢数据。新增 `DirtyFlag` / `SaveIntervals` 纯逻辑类与单测。
- **19 个怪物配置的 556 条发币命令追加 `--silent`**：击杀掉落不再向控制台刷发放确认消息。

### Added

- **`/exam coin give|take|set <玩家> <数量> [--silent]`**：新增可选 `--silent` 参数，静默执行
  不输出操作结果消息（供 MythicMobs 掉落等高频自动调用使用）。权限不足 / 参数错误 / 玩家不存在
  仍提示，便于排错。新增 `CoinCommandArgs` 参数解析与单测。

## [2.3.2] - 2026-12-06

### Fixed

- **模拟考核不再暴露给玩家**：2.0 把模拟考核注册进了主考核列表，导致
  `/exam list`、`%examofpve_available_exams%`、`/exam playing` 人数总览、
  Tab 补全全部出现 `sim-l1-30m` 这类内部 ID。以上出口现在统一按
  `simulation.id-prefix`（默认 `sim-`）过滤，模拟考核对玩家完全无感知，
  唯一入口仍是 `/exam sim start`。
- **堵住绕过口**：此前 `/exam start sim-l1-30m` 会把模拟考核当正式考核运行
  （不打模拟标记，正常结算统计与排行，可污染排行榜）。普通入口现在直接拒绝
  并提示使用 `/exam sim start`（新消息键 `sim-start-denied`）。

## [2.3.1] - 2026-12-04

### Added

- **商城 I 类「原版物资」17 项商品上架**（内置 shop.yml）：煤炭块/铜块/铁块/
  金块/钻石块/绿宝石块/红石块/青金石/下界合金锭/鞘翅/凋零骷髅头颅/
  不详之瓶（V级）/旋风棒/重锤核心/刷怪笼/附魔金苹果/不死图腾。
  单价按策划表配置（1~300 怪物币），兑换次数限制统一为每周重置
  （999/64/3/10/27），限购商品的 `max-amount` 与周限购一致。
- 新增 `ShopCatalogTest`：从内置 shop.yml 读取 17 项配置，逐项校验单价、
  限购、周期为 weekly、材质在 Paper 1.21.11 中真实存在（本次测试抓出
  `OMINOUS_BOTTLE_5` 不存在，已改为 `OMINOUS_BOTTLE` + 数据组件命令发货）。

### Changed

- TrMenu `dungeon-shop.yml` 重做为 17 格商城：单价/上限/本周剩余经 PAPI
  变量实时显示；单次输入上限与各商品 `max-amount` 对齐；其他五个大分类
  以 BARRIER 图标预留（II~VI 待策划）。
- 不详之瓶（V级）用
  `give %player% minecraft:ominous_bottle[minecraft:ominous_bottle_amplifier=5] %amount%`
  发货（1.21 的 V 级是数据组件，不是独立材质）。

## [2.3.0] - 2026-12-03

### Changed

- **商城商品配置支持任意特殊物品**（`shop.yml` 结构升级）：
  - 商品节点新增 `material` 字段（购买的物品）：原版物品填材质名
    （如 `NETHERITE_INGOT`，大小写不敏感），插件直接把
    `material × 数量` 发放进背包（按材质最大堆叠分批，背包满掉落原地），
    无需再写 `give` 命令；特殊物品（MythicMobs / ItemsAdder 等）填
    `AIR` 或省略，由 `commands` 发货；
  - `commands` 保持控制台逐条执行（支持多条，`%player%/%amount%/%total%`），
    配置了 commands 时优先按命令发货；
  - 商品有效性规则放宽：`commands` 与可直发的 `material` 至少配一个
    （都缺才判无效）；reload 时对识别不了的 `material` 提前打日志警告；
  - 兼容旧写法：仅 `commands` 的旧商品配置不变仍可用。
- 新增 `ShopItemConfig.getMaterial()`；`ShopPurchaseTest` 增至 14 用例
  （材质直发 / AIR+命令 / 省略 material / 无效组合 / 小写材质名）。

## [2.2.0] - 2026-12-03

### Added

- **商品周期购买上限**：
  - `shop.yml` 新增可选 `buy-limit` 段（`amount` + `period`，period 支持
    daily / weekly / monthly / total，默认 weekly），按服务器本地时区在
    自然边界（每天 / 每周一 / 每月 1 日的 00:00）自动重置；
  - 购买时校验当前周期剩余可购数（上限 − 本期已购），超限阻止购买并提示
    上限 / 已购 / 剩余 / 重置时间；上限校验在扣款之前；
  - 已购统计存于 data.yml `shop-purchases.<uuid>.<itemId>.<periodId>`，
    购买成功即累计（发货之前），周期键随切换自动清理；
  - 新增 PlaceholderAPI 变量：`%examofpve_shop_<商品ID>_price%`（单价）、
    `%examofpve_shop_<商品ID>_limit%`（周期上限，无上限 -1）、
    `%examofpve_shop_<商品ID>_remaining%`（当前周期剩余可购，随购买即时
    减少、周期切换回满，无上限 -1）；
  - `/exam shop list` 追加每商品的周期上限说明；购买成功提示追加本期剩余。
- 新增 `ShopPeriod` / `ShopLimitPeriod`（周期纯计算，可单测）与 4 个新测试，
  共 51 个单元测试。

### Changed

- TrMenu 商城菜单 lore 改用 `shop_*_price / _remaining` 变量实时展示，
  限购用尽时左键直接提示，不再弹出告示牌。

## [2.1.0] - 2026-12-03

### Changed

- **怪物币机制全面内置，移除 CMI 依赖**：
  - 账本内置：余额存于 data.yml 的 `coins.<uuid>` 节；奖励发放（grantCoin）
    不再走 `settings.coin-command` 模板（已删除该配置项），直接写内置账本；
  - 商城内置：新增 `com.examofpve.shop` 包（`ShopManager` / `ShopItemConfig` /
    `ShopPurchase` / `ShopParseUtil`），商品在 `shop.yml` 配置；
    购买命令 `/exam shop buy <id> [数量]` 在主线程单 tick 内完成
    价格校验（服务端单价×数量，绝不信客户端金额）→ 余额检查 → 扣款 →
    发货命令（%player%/%amount%/%total%）→ 结果提示；
  - 命令接口：`/exam coin`（查余额）、`/exam coin give|take|set <玩家> <数量>`
    （管理）、`/exam coin migrate <玩家>`（旧 CMI 余额一次性迁入，只读不写）、
    `/exam shop list`、`/exam shop reload`；
  - 变量接口：新增 `%examofpve_coin%`（余额）与 `%examofpve_coin_earned%`
    （累计获得），TrMenu / 悬浮字改用本插件变量，不再读 CMI usermeta；
  - 权限：新增 `examofpve.shop`（默认所有人）。

### Added

- `ShopPurchaseTest`（8 用例）：价格计算、余额校验、数量解析、
  商品配置解析（无发货命令 / 负单价拒绝）与"总价只由服务端计算"的防御性回归。

### Notes

- 前端迁移指引：TrMenu 商城菜单中所有 `%cmi_user_metaint_monster_coin%`
  替换为 `%examofpve_coin%`，购买按钮改为 `command: exam shop buy <id> <数量>`；
  CMI CustomAlias 中的 dungeonshop 购买别名可整体删除。
- 旧余额迁移：升级后执行 `/exam coin migrate <玩家>`（逐玩家），
  迁移完成后 CMI 中的 `monster_coin` meta 可自行清理；插件运行期不再读写 CMI。

## [2.0.1] - 2026-12-03

### Fixed

- **旧版配置兼容**：`settings.pause-double-click-ms`（旧键）带引号的数字写法
  （如 `"700"`）此前被 `getLong` 静默回退为默认值；现已显式解析数字字符串
  （`ConfigManager.compatLong`），新旧键兼容行为抽为
  `resolvePauseClickWindowMs` 并纳入单测覆盖。

### Added

- **旧版配置自动兼容回归测试**（`LegacyConfigCompatibilityTest`，9 个用例）：
  夹具取自 v1.5.2 发布提交（`git show 3f2e82d`）原样提取，覆盖：
  - 旧 config.yml（无任何 2.0 键）→ simulation / coin-command /
    leaderboard-size / log-capacity 全部走内置默认值；
  - 旧 Exams/*.yml（无 world-group / allowed-commands / coin）→ 正常解析并
    补默认值（world-group=shared、怪物币=0、命令白名单回退全局）；
  - 更早期的纯数字挑战奖励写法（`challenge-rewards: {3: 2}`）→ 解释为点券；
  - 旧 messages.yml 缺少 sim-* / coin-reward 文案 → 运行时自动使用内置默认文案
    （setDefaults 兜底），旧文件自定义内容不受影响；
  - 旧 data.yml（无 coin-earned）→ 新字段补 0、旧字段原样保留，零迁移；
  - 旧版集中式 config.yml（exams/mob-pools 内联）→ 迁移拆分后可直接被 2.0 解析链消费。

### Notes

- **升级到 2.0.1 无需任何手动配置迁移**：旧版数据目录（config.yml、
  messages.yml、Exams/、mob_pools/、data.yml）原样保留即可，
  首次启动自动补齐缺失行为；新增配置项均为可选（有默认值）。

## [2.0.0] - 2026-12-01

### Added

- **模拟考核原生内置**（原 `SIMULATION-source-patch` 升级为原生模块）：
  - 新增 `com.examofpve.sim` 包（`SimSettings` / `SimManager` / `SimCommand`）；
  - `/exam sim start <考核ID> [秒数] [god|nogod]`、`/exam sim queue`、`/exam sim duration <秒>`；
  - 时长运行时覆盖：`startExam` 新增重载，秒数夹取到 `[duration.min-seconds, 3600]` 硬上限；
  - 全局并发闸门（`simulation.max-concurrent`，默认 4）+ FIFO 排队 + 离线自动出队；
  - 无敌生命周期绑定 CMI `tgod`，会话结束 / 掉线立即清除，杜绝残留无敌；
  - 模拟考核零结算：不写入统计 / 排行 / 考核日志，不发放任何奖励（防刷硬约束）；
  - `simulation.allowed-commands-mode`：`all`（默认，完全解禁命令）/ `whitelist`。
- **按考核命令白名单**：`Exams/<id>.yml` 新增可选 `allowed-commands`，未配置时回退全局白名单；
  匹配逻辑抽取为 `CommandMatcher` 工具类并补充单元测试。
- **怪物币奖励通道（coin）**：`rewards` / `first-win-rewards` / `challenge-rewards` 各档新增
  可选 `coin` 字段，走全局 `settings.coin-command` 模板（默认 CMI usermeta increment），
  固定数值不乘挑战倍率；累计获得量写入统计（`stats.<uuid>.<exam>.coin-earned`）。
- **排行榜容量可配**：`settings.leaderboard-size`（10~50，默认 10）；考核日志条数可配
  `settings.log-capacity`（5~100，默认 20）。
- **新增 PlaceholderAPI 变量**：
  - `%examofpve_top_<id>_<rank>_name/time/fmt%`（rank 支持到 leaderboard-size）；
  - `%examofpve_rank_<id>_pos%`：玩家在某考核排行榜的当前名次；
  - `%examofpve_total_wins%`：玩家全考核总通关数；
  - `%examofpve_stats_<id>_coin_earned%`：累计怪物币获得量。
- 考核配置新增可选 `world-group` 字段（世界池分组标记）；加载时对多考核共用同一世界的
  情况输出警告。
- **no-armor 挑战封堵**：监听 `PlayerArmorChangeEvent`，任何途径穿戴的护甲在事件后立即
  剥离并退回背包（背包满则掉落原地）；副手槽放入护甲同步拦截。

### Changed

- 版本更新至 2.0.0；`plugin.yml` 软依赖新增 CMI，usage 更新包含 sim。
- `/exam reload` 现在同步热更新模拟考核设置（`SimSettings.reload`）。
- 暂停提示明确 MythicMobs OnTimer 类计时技能在暂停期间可能仍会施放（边界如实告知）。
- `ConfigManager` 新增 `getConfig()` 访问器，供 2.0 模块在 reload 时复用同一份解析结果。

## [1.5.3] - 2026-11-28

### Added

- 新增 PlaceholderAPI 变量 `%examofpve_current_multiplier%`，显示玩家当前已选择挑战的最终倍率；未进入考核时也可用。
- 新增 `CHANGELOG.md`，按 Keep a Changelog 格式记录版本变更。

### Changed

- 版本更新至 1.5.3。

## [1.5.2] - 2026-11-28

### Fixed

- 修复 Paper 1.21.11 下考核生物高频“移除→重生”循环导致的问题：
  - 生物模型抽搐、卡在原地无法移动或攻击；
  - 普通攻击因出生无敌帧无法命中，只有长矛突刺等特殊伤害可命中；
  - 有装备的生物反复播放装备穿戴音效。
- 不再把 `EntityRemoveFromWorldEvent` 直接视为永久消失；该事件也会在区块卸载时触发。
- 生成生物前主动加载其所在区块，避免实体生成后立即被卸载。
- 改为每秒对账：跳过未加载区块，连续两次确认缺失后才重新生成，避免瞬时误判。
- 插件关闭时取消生物对账任务。

## [1.5.1] - 2026-11-22

### Added

- 新增 `Exams/` 配置目录，每个考核使用独立的 `Exams/<id>.yml`，文件名即考核 ID。
- 新增 `mob_pools/` 配置目录，每个怪物池使用独立的 `mob_pools/<id>.yml`，文件名即池名。
- 新增旧版集中式配置自动迁移：
  - 自动备份为 `config.yml.legacy-<时间>.bak`；
  - 把旧 `exams` / `mob-pools` 节拆分到独立文件；
  - 迁移成功后从 `config.yml` 移除旧节；
  - 已有新格式文件优先，不覆盖手写配置；
  - 迁移失败时保留旧节并兼容读取。
- 新安装自动生成 `Exams/exam1.yml`、`Exams/exam2.yml` 与 `mob_pools/undead.yml` 示例。
- 新增配置迁移、默认配置文件解析等单元测试。

### Changed

- `config.yml` 现在只保留全局设置、挑战倍率、消息与公告等配置。
- `/exam reload` 会重新加载 `Exams/` 与 `mob_pools/` 目录。
- 版本更新至 1.5.1。

### Fixed

- 修复旧配置迁移到新目录时的嵌套配置丢失问题，挑战奖励等嵌套数据会完整保留。

## [1.5.0] - 2026-10-30

### Added

- 新增考核开放/结束全服公告：
  - 可配置公告总开关；
  - 公告文案支持 `{exam}`、`{id}`、`{window}` 占位符；
  - 开放与结束可分别配置音效、音量与音高；
  - 公告同时输出到服务器控制台。
- 新增 `no-weapon` 挑战，禁止剑、斧、重锤与所有矛（`*_SPEAR`）。
- 新增旧挑战 ID `no-sword-axe` 到 `no-weapon` 的配置、权限列表与玩家选择迁移。

### Changed

- 原 `no-sword-axe` 挑战更名为 `no-weapon`，显示名改为“禁用武器（剑/斧/重锤/矛）”。
- 版本更新至 1.5.0。

### Fixed

- 修复旧挑战 ID 在玩家数据与 `allowed-challenges` 中残留后不生效的问题。

## [1.4.1] - 2026-10-25

### Changed

- 升级构建目标到 Paper 1.21.11。
- `plugin.yml` 的 `api-version` 更新为 `1.21`。
- Multiverse-Core 构建依赖更新到 5.8.1。
- MythicMobs 构建依赖更新到 5.13.0。
- PlaceholderAPI 构建依赖更新到 2.12.3。
- 更新 README 环境要求、依赖说明与兼容性验证记录。

### Fixed

- 修复 `paper-api` 版本在 `pom.xml` 中硬编码、未跟随 `paper.version` 属性的问题。
- 完成 Paper 1.21.11 实机启动、软依赖缺失启动与命令冒烟验证。

## [1.4.0] - 2026-10-24

### Added

- 新增区域随机生成：
  - 支持字符串 `region: "x1,z1,x2,z2"` 与映射配置；
  - 生成点不会位于方块内部；
  - 同一区域点位保持至少 2 格间距，区域位置不足时放宽间距；
  - 支持可选 Y 范围与自动寻找固体地面；
  - 生物消失后优先在原安全位置重生。
- 新增剩余怪物高亮：
  - 剩余目标数不超过总数 20% 时给予存活怪物发光效果；
  - 尚未生成的目标在生成时同步发光；
  - 支持玩家个人开关。
- 新增个人设置命令 `/exam settings`，支持查看与切换 `mob-glow`，设置持久化到 `data.yml`。
- 新增考核暂停次数记录：
  - 最终结算消息附带暂停次数；
  - `/exam log` 的考核记录显示暂停次数。
- 新增区域解析与相关配置单元测试。

### Changed

- 区域点位与固定点位可混合使用。
- 版本更新至 1.4.0。

## [1.3.1] - 2026-10-24

### Added

- 新增命名怪物池与点位内联怪物池；每个生成点可独立随机抽取生物。
- 新增 JUnit 单元测试与 Maven Surefire 配置。
- 新增考核收尾状态保护，避免结束流程重复执行或在收尾窗口破坏地图。

### Changed

- 命令白名单改为按命令标签精确匹配，避免 `/msg` 放行 `/msgfoo`。
- 完善世界保护覆盖范围，考核结束后恢复更多类型的方块变更。
- 版本更新至 1.3.1。

### Fixed

- 修复考核重复结束、收尾窗口内方块保护失效与并发状态问题。
- 修复挑战倍率在 `/exam reload` 后残留旧值的问题。
- 修复浮点倍率显示尾数（如 `2.3799999999999994`）的问题。
- 修复暂停/退出/死亡场景下部分状态未正确清理的问题。

---

> 更早版本未保留逐项变更记录；从 1.3.1 起按 Keep a Changelog 格式维护。
