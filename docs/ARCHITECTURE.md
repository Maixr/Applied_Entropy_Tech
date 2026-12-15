# 架构（代码 + 文件）

## 1. 包职责表（`src/main/java/com/maixr/entropytech»）

| 包 | 职责 | 关键入口 |
|---|---|---|
| （根） | 模组主类、能力注册、升级卡关联、日志器 | `EntropyTech»（`registerCapabilities» 是所有能力的唯一登记处） |
| `registry» | 方块/物品/方块实体/创造标签/能力适配 | `EntropyBlocks»、`EntropyBlockEntities»、`EntropyItems»、`FEEnergySink»、`CombinedItemHandler» |
| `content.entropy» | 熵系统：键、类型、存储、反应室、反合成、元件 | `EntropyAssemblerBlockEntity»、`EntropyStorage» |
| `content.meteor» | 陨石线：繁育仓、两档催化室、矿石池、自动输出 | `MeteorBreedingChamberBlockEntity»、`CatalystRoomBlockEntity»、`OutputPusher»、`MeteorMachineExposure»、`MeteorRecipeFilter» |
| `content.machine» | 原始驱动器/终端、格子几何、关闭检测 | `PrimitiveDriveBlockEntity»、`PrimitiveTerminalMenu»、`PrimitiveTerminalCloseWatcher» |
| `content.controller» | 控制器分级与频道支持 | `PrimitiveControllerBlock»、`PrimitiveControllerChannelSupport» |
| `content.block / items / generator / rules / channel» | 装饰方块、物品、数据生成、规则、标签 | — |
| `compat» / `compat.jei» | JEI 插件与分类 | `EntropyJeiPlugin»、`CatalystCategoryBase» |
| `client» | 客户端渲染类型、指南书入口 | `EntropyBlockRenderTypes»、`EntropyGuide» |
| `mixin» | 6 个核心注入点 | `PathingServiceMixin»、`TerminalMenuCloseMixin»、`PrimitiveController*Mixin»、`*AnnihilationPlaneSkyDustMixin» |
| `gametest» | 26 个自动化测试 | `BlockDropGameTest»、`DriveSyncGameTest»、`ControllerTierGameTest» |

依赖方向：`content.*» → `registry» → （根）能力注册；`compat» 单向依赖 `content» 与「registry»；`client» 只依赖 GUI/渲染。

## 2. 关键类（25 个，改之前先读）

**主线（陨石）**
1. `CatalystRoomBlockEntity» — 两档共用的催化室逻辑：18 格库存（0 活性陨 / 1 期望槽 / 2–17 输出）、通用流体槽、耗电、概率产出、输出推送、ME 存储挂载。
2. `CatalystRoomBlock» — 方块层：朝向策略（`OrientationStrategies.horizontalFacing()»）、`POWERED» 状态、邻居变化刷新。
3. `CatalystRoomMenu» — 槽位/同步（`@GuiSync» 进度与水量）、`IFluidTankHandler»、方向面板入口。
4. `client.CatalystRoomScreen» — 进度条、`FluidTankSlot»、工具栏按钮、水槽边框精灵。
5. `CatalystTier» — 两档参数（卡槽数 / 缓存 / 每次耗能 / **流体容量 10 B / 50 B**）。
6. `CatalystOrePool» — 铁镐级 15 种、钻石镐级 14 种矿池。
7. `MeteorBreedingChamberBlockEntity» / `...Block» / `...Menu» / `client...Screen» — 繁育仓同构实现。
8. `OutputPusher» — 每 tick 向配置方向推物品（按格上限、单次 1 件循环）。
9. `MeteorMachineExposure» — 把机器库存拼成对外的标准 `IItemHandler»（输入段只进不出 + 配方过滤、输出段只出不进 + 按面判定）；0.18.0 之前的 `MachineItemHandler» 只包输入槽，管道/SFM 因此看不到产物。
10. `MachineItemStorage» — 暴露给 ME 网络的 `MEStorage»（输入可插、输出可抽）。
11. `SimplePoweredMachineBlock(Entity)» — 占位机器（熵能催化室 1,000,000 FE / 离心降解室 200,000 FE），只有缓存与贴图切换。

**熵系统**
12. `EntropyKeyType» / `EntropyKey» — 自定义 `AEKeyType» 与键。
13. `EntropyStorage» — 把熵缓存挂成网络 `MEStorage»（对接样板：照它写其他存储）。
14. `EntropyAssemblerBlockEntity» — 反应室主逻辑，也是"机器该长什么样"的参照。
15. `EntropyStorageCell» / `EntropyUncrafting» — 存储元件与反合成。

**机器/终端**
16. `PrimitiveDriveBlockEntity» / `DriveGeometry» / `DriveTier» — 4 种格子数驱动器的几何与逻辑。
17. `PrimitiveDriveMenu» / `client.PrimitiveDriveScreen» — 按格子数分 4 个 MenuType 与 4 份样式。
18. `PrimitiveTerminalBlockEntity» / `...Menu» / `PrimitiveTerminalCloseWatcher» — 终端与关闭副作用。
19. `PrimitiveControllerBlock» / `PrimitiveControllerChannelSupport» — 控制器分级与频道。

**注册与集成**
20. `EntropyTech» — 主类；**所有能力注册都在这里**（节点宿主、物品、FE、流体）。
21. `EntropyBlocks» / `EntropyBlockEntities» / `EntropyItems» — 内容登记。
22. `FEEnergySink» — FE ↔ AE 电源适配（净 `IExternalPowerSink» 路线）。
23. `EntropyJeiPlugin» + `compat/jei/*» — 三个分类（繁育、贫陨、富陨）。
24. `EntropyGuide» — GuideME 入口与页面索引。
25. `EntropyBlockRenderTypes» — 透明/发光渲染类型登记。

## 3. 三条数据流（排查时按链路走）

**A. 供电**
`AE 线缆/FE → 机器内部缓存（fillInternalFromGrid 或 FEEnergySink） → POWERED 状态 → _on/_off 模型»
- AE 侧：每 tick `fillInternalFromGrid()» 从 `grid.getEnergyService().extractAEPower(space, MODULATE, PowerMultiplier.ONE)» 灌内部缓存。
- FE 侧：`Capabilities.EnergyStorage.BLOCK» → 自己的 `IEnergyStorage» → 写 `setInternalCurrentPower»。
- 判定：净 `isPoweredNow() = getAECurrentPower() > 1» → `markForUpdate()» → 方块状态 `powered» → 模型切换。

**B. 催化流程**
`槽 0 活性陨 + 1000 mB 流体 + 每次耗电 → 概率产出 → 输出槽 2–17 → OutputPusher / ME 抽取»
- 概率：每种矿 15%，期望槽每件 +2%（上限 100%），期望物不消耗。
- 进度：净 `progress = Math.min(ticksNeeded, progress + ticks)»，净 `ticks» 是"距上次调用经过的 tick 数"。

**C. ME 自动化**
`ME 接口/样板供应器/管道/SFM → Capabilities.ItemHandler.BLOCK → MeteorMachineExposure（输入段） → 输入槽»
`机器 → IStorageProvider.mountInventories → MachineItemStorage → 网络可取»
`邻居线缆 → AECapabilities.IN_WORLD_GRID_NODE_HOST → 节点被看见 → 连成网格»

## 4. 资源与文件架构

`src/main/resources/»
- `assets/entropy_tech/blockstates/*.json» — 21 个；机器用 `facing × powered» 变体。
- `assets/entropy_tech/models/block/*.json» — 32 个；每台机器 `_on» / `_off» 两份。
- `assets/entropy_tech/textures/block/<machine>/» — 六面贴图；净 `front.png» 是动画（净 `.mcmeta frametime: 4»）。
- `assets/entropy_tech/textures/gui/» — GUI 底图与 JEI 底图（**必须 256×256 画布**）。
- `assets/ae2/screens/*.json» — AE2 界面样式（`widgets» 声明必须与 Java 侧 `widgets.add» 完全一致）。
- `assets/entropy_tech/ae2guide/» + `_zh_cn/» — 18 篇指南，YAML front matter 必填 `navigation/categories/item_ids»。
- `data/entropy_tech/recipe» 120 个；`loot_table/blocks» 掉落表；`tags»。
- `tools/» — 40+ 个贴图/JSON 生成脚本（Java 单文件 + node 脚本），**不参与构建**，只在需要重生成资源时手动跑。

**贴图烘焙管线（改正面前必读）**
净 `front_base.png»（机体，无标识位） + `machine_model_icon.png»（16×16 图标表）
 → `BakeFront.java» 把图标烤到每帧 (3,3) 5×4
 → 输出净 `front.png»（16×160，10 帧）与净 `front_off.png»（图标去饱和）
图标坐标：繁育仓 (8,0)、富陨 (0,0)、贫陨 (0,4)、熵能 (8,4)、离心 (0,8)。

## 5. 数据驱动配方（0.17.0 起）

| 文件 / 类 | 职责 |
|---|---|
| `content/recipe/CatalystRoomRecipe` | 催化室一条配方（tier / order / output / chance / energy / time） |
| `content/recipe/CentrifugalDegradationRecipe` + `OreCandidate` + `CentrifugalChances` | 离心室一条配方（input / family / outputs / chances / energy / time） |
| `content/recipe/MeteorBreedingRecipe` + `BreedingRules` | 繁育仓一条配方（input / catalyst / output / rules / energy / time） |
| `content/recipe/EntropyRecipeLookup` | 机器与 JEI 的唯一查询入口：按 game tick 缓存 `RecipeManager` 结果、排序、材质族、同族随机目标 |
| `registry/EntropyRecipes` | 三个 `RecipeType` + `RecipeSerializer` 的 DeferredRegister（`Registries.RECIPE_TYPE` / `RECIPE_SERIALIZER`） |
| `data/entropy_tech/recipe/catalyst_room_*`、`centrifugal_degradation_meteor_*`、`meteor_breeding_chamber_*` | 配方 JSON（59 个），id = `entropy_tech:<文件名>` |

数据流：`RecipeManager → EntropyRecipeLookup（按 tick 缓存） → 机器 tick（该类型无匹配时回退 0.16.9 硬编码表）`；
JEI：`RecipeManager → EntropyJeiPlugin#registerMachineRecipes → 四个 JEI 分类`。

⚠️ `OreCandidate` 的标签字段名是 `tag_id` 而不是 `tag`：Almost Unified 这类统一器会把配方 JSON 里
任何 `{"tag": ...}` 改写成它的「官方」物品，破坏「取标签里第一个物品」的旧语义。详见 `docs/TODO.md` 0.17.0 节。

## 5. 陨石机器槽位布局与能力暴露（0.18.0 统一约定）

> 三台机器：`CatalystRoomBlockEntity`（贫/富催生室）、`MeteorBreedingChamberBlockEntity`、`CentrifugalDegradationRoomBlockEntity`。
> 逆熵装配室 / 控制器 / 驱动器 / 终端**不在**本约定内。

### 5.1 槽位布局表（铁律：**输入固定在前 N 格、输出固定在后 M 格、升级槽独立**）

| 机器 | 输入段 | 输出段 | 内部槽总数 | 升级槽 | 机器内部其他存储 |
|---|---|---|---|---|---|
| 贫陨 / 富陨催生室 | 0 = 活性陨，1 = 期望槽（共 **2**） | **2..17**（16 格） | 18 | 贫陨 4 / 富陨 6（`upgrades`，独立） | 流体槽 1 格（贫陨 10 B / 富陨 50 B） |
| 陨石繁育仓 | 0/1 = 活性陨（催化物），2 = 陨石粉（共 **3**） | **3**（1 格） | 4 | 4（`upgrades`，独立） | — |
| 离心降解室 | 0 = 陨孕矿（共 **1**） | **1..14**（14 格） | 15 | 5（`upgrades`，独立） | — |

- 常量：`CatalystRoomBlockEntity.INPUT_SLOT_COUNT / OUTPUT_FIRST / OUTPUT_SLOT_COUNT / SLOTS`、`MeteorBreedingChamberBlockEntity.*`、`CentrifugalDegradationRoomBlockEntity.INPUT_SLOT / OUTPUT_FIRST / OUTPUT_COUNT / SLOTS`。
- **升级槽永不出现在对外的 `IItemHandler` 里**（它们在 `UpgradeInventories.forMachine(...)` 返回的 `IUpgradeInventory` 中，属于另一份库存）。
- 存档兼容：`inv` 仍由 AE2 的 `AEBaseInvBlockEntity.saveAdditional/loadTag` 以 NBT 键 **`inv`** 写入/读出（`item0..itemN`），**键名与槽位下标全程未变**，所以旧存档不会丢物品。

### 5.2 能力暴露方式（照 AdvancedAE「反应仓」的做法）

| 能力 | provider | 语义 |
|---|---|---|
| `Capabilities.ItemHandler.BLOCK` | `(be, side) -> be.getExposedItemHandler(side)`（在 `EntropyTech.registerCapabilities`） | 见下 |
| `Capabilities.FluidHandler.BLOCK` | `(be, side) -> be.getFluidHandler()`（仅两档催生室） | AE2 `GenericStackFluidStorage` 包 `GenericStackInv`；**只收水 / 岩浆** |
| `Capabilities.EnergyStorage.BLOCK` | `(be, side) -> be.getFeHandler()` | FE → 内部 AE 缓存 |
| `AECapabilities.IN_WORLD_GRID_NODE_HOST` | 见 `EntropyTech.registerNodeHost` | 不改 |
| `appeng.api.storage.IStorageProvider` | `mountInventories` | **保持 0.17.x 现状**（AE 网络路径不动） |

物品能力内部（`content/meteor/MeteorMachineExposure`）：

```
CombinedInternalInventory(
    FilteredInternalInventory(machineInv.getSubInventory(0, 输入槽数),   输入过滤器),
    FilteredInternalInventory(machineInv.getSubInventory(输入槽数, 总槽数), 输出过滤器))
→ InternalInventory.toItemHandler()   // 交回 NeoForge 能力层
```

- 输入过滤器：`allowExtract = false`（反应物保护）、`allowInsert = 配方驱动规则`（逐格，见 `MeteorRecipeFilter`）。
- 输出过滤器：`allowInsert = false`、`allowExtract = 该面是否在机器的 `allowedOutputs` 里`（`IDirectionalOutputHost`）。
- 逐面缓存 6+1 份视图（`EnumMap`），但「能否抽取」是**回调里实时判定**，玩家改完输出方向立即生效。
- `side == null`（不带方向的查询）语义 = 并集：输入仍可写、输出可抽。

> ⚠️ **配方驱动过滤的回退**：某类型配方被数据包删光时，机器会回退 0.16.9 的硬编码表继续工作，
> 输入过滤同步回退（催化剂 → `CatalystOrePool`、离心 → `CentrifugalOreData.isConvertible`、繁育 → `ae2:sky_dust`）。
> 否则会出现「机器能干活但什么都塞不进去」的死锁。

### 5.3 交互防御（问题 3「被踢出服务器」）

- 三台方块的 `useWithoutItem` 一律走 `MachineInteraction.openMenuSafely(name, level, action)`：
  **服务端**执行开界面（`MenuOpener.open` 整条链路同步执行，含菜单构造器与 `initMenu`），
  抛 `Exception` → 记 ERROR 日志 + 返回 `InteractionResult.PASS`，玩家不会被踢；**客户端**只回 `SUCCESS` 不执行动作。
- 三个菜单的 `broadcastChanges` / `standardDetectAndSendChanges` 全部包 `try/catch(Exception)` + 记 WARN：
  这两处每 tick 跑一次，是「静默掉线」最典型的抛出点。
- 所有新增的能力回调遇到未知/空状态一律返回安全值（`null` / `0` / `false`），绝不抛 NPE。
- **⚠️ 根因未定位**：没有现场 `logs/latest.log`，本轮只做到「加了防御 + 有测试兜住」，
  不等于问题 3 已修复（见 `docs/TODO.md` 的 ⚠️ 清单）。
