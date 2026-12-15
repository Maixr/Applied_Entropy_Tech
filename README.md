# AE2 熵变科技 / entropy_tech —— 工程说明与开发路线

## ⚠️ 交付约定（每轮任务都必须遵守）

1. **版本号每轮 +1**：`gradle.properties` 的 `mod_version` patch 递增
   （0.1.0 → 0.1.1 → 0.1.2 …）。**即使只改贴图/模型/配方也要递增** ——
   版本号代表「交付批次」，不只是代码变更。
2. **部署时必须先删掉 `mods` 里的旧版本 jar**：版本号变了 ⇒ 文件名变了，
   两个同名 modid 的 jar 并存会被**同时加载**，行为不可预测。
   备份到 `backups\entropy_tech\superseded-<时间>-<原文件名>`。
3. **贴图/模型改动无需重启游戏**（游戏内 **F3+T** 重载即可）；
   **改了 `.java`（class）必须重启**。
4. 每轮跑 `gradlew build runGameTestServer --offline`，全绿才算完成。
5. 交付说明写到 `D:\mod creater\releases\entropy_tech\交付说明.md`。
6. **每轮对话都要先用 `grill-me` skill**（用户 2026-10-07 明确要求的长期指令）：
   在动手写任何代码之前，用 `ask_user_question` 一次一个问题地把设计决策问清楚，
   直到「所有分支都收敛」；能自己查代码/文件回答的不要问用户。
   最后给出决策汇总 + 开放问题 + 商定的下一步。

> 创建：2026-10-03
> 目标：NeoForge **1.21.1** + AE2 **19.2.18**，仅单端（不做 1.20.1）
> 部署：`D:\.minecraft\versions\new project\mods\`
> 工程：`D:\mod creater\mods\entropy_tech\`

---

## 1. 当前状态：脚手架已构建成功并通过验证

```
BUILD SUCCESSFUL in 4m 51s
产物：build\libs\entropy_tech-0.1.0-neoforge+mc1.21.1.jar  (4,595 bytes)
```

**已逐项验证**（不是"应该能跑"）：
- `neoforge.mods.toml` 的 `${}` 占位符**已正确展开**（modId=entropy_tech、version=0.1.0、依赖 ae2 [19,)）
- `pack.mcmeta`、`entropy_tech.mixins.json` 均正确随包产出
- 主类 `com/maixr/entropytech/EntropyTech.class` 已编译进包
- jar 内无多余内容（只有 1 个类 + 3 个元数据 + 2 个 lang）

---

## 2. 构建方式（本机 maven.neoforged.net 不可达）

工程已配好**本地 maven 镜像探测**，默认离线可构建：

```powershell
cd "D:\mod creater\mods\entropy_tech"
.\build_run.ps1                  # 离线（默认）
.\build_run.ps1 -Task compileJava  # 只编译
```

镜像探测顺序（settings.gradle 与 build.gradle 一致）：
1. `..\_maven`（本工程自己的镜像，如将来铺设）
2. `..\skilled craftsmaid\_maven`（**复用已有镜像，只读引用，不修改对方**）

NeoForge 版本固定 **21.1.248**（本地已解好的 userdev；运行时实例是 21.1.251，补丁级向前兼容）。

> ⚠️ 首次构建要跑完 neoForm 全链路（decompile→patch→recompile），约 **5 分钟**。
> 之后有缓存，改动源码的增量构建很快。

---

## 3. 三条玩法线的 AE2 接入方式（已全部源码级核实）

### 3.1 新增机器

**A. 线缆上的"部件"（part）—— 最轻量**
继承 `appeng.parts.AEBasePart`，物品用 AE2 的 `PartItem` 或自己实现 `IPartItem<P>`：
```java
// 物品侧：IPartItem<P> { Class<P> getPartClass(); P createPart(); }
// 放置：PartHelper.usePartItem(ctx)  (在 Item#useOn 里转发)
// 查找：PartHelper.getPart(level, pos, side)
```
注意：`PartModels.registerModels(PartModelsHelper.createModels(partClass))` 必须在客户端初始化时调用，
否则部件无模型。

**B. 独立方块（block + block entity）—— 要接 AE 网络时**
AE2 提供现成基类，**不需要自己写 IInWorldGridNodeHost**：

| 基类 | 用途 |
|---|---|
| `appeng.blockentity.grid.AENetworkedBlockEntity` | 纯接入网络的方块 |
| `appeng.blockentity.grid.AENetworkedInvBlockEntity` | 带物品栏的（自动做 NBT 存读 + 掉落） |
| `appeng.blockentity.grid.AENetworkedPoweredBlockEntity` | 带 AE 能量存储的 |

它们都实现了 `IGridConnectedBlockEntity`（已含 `IInWorldGridNodeHost` / `IActionHost` / `IOwnerAwareBlockEntity`），
只需继承并实现 `createMainNode()`（一般不用重写，基类已建好）。

方块侧继承 `appeng.block.AEBaseEntityBlock<T>`，在构造里 `setBlockEntity(类, 类型, clientTicker, serverTicker)`。

**C. 让机器"参与合成"**：实现 `appeng.api.networking.crafting.ICraftingProvider`，
并用 `IManagedGridNode.addService(ICraftingProvider.class, this)` 挂上 → 就能接收样板供应器推送的作业。

**D. 被精确调度的 tick**：实现 `appeng.api.networking.ticking.IGridTickable`，
注册进 `grid.getTickManager()`，用 `TickingRequest(min, max, sleeping)` 声明节奏。
（AE2 的 tick 管理器会按"有无活干"自动把机器休眠，比 BlockEntityTicker 省性能。）

**E. 图形界面**：菜单继承 `appeng.menu.AEBaseMenu`，用 `MenuTypeBuilder.create(factory, HostInterface.class).build(id)` 构造 MenuType
（它会自动把 opener 注册进 `MenuOpener`）。屏幕继承 `appeng.client.gui.AEBaseScreen`。

### 3.2 新增合成配方 —— **纯数据驱动，零 Java**

AE2 的配方类型是标准原版 `RecipeType`，直接用 JSON 写在 `data/<你的命名空间>/recipe/<ae2的路径>/xxx.json`，
`"type"` 填 `ae2:xxx` 即可。**可以在自己的命名空间下给 AE2 的配方类型加配方。**

已知全部 `ae2:` 配方类型（`AERecipeTypes.java` 实测）：

| 配方类型 | 用途 |
|---|---|
| **`ae2:entropy`** | **熵变**：`mode` 为 `heat`/`cool`，把方块/流体变成另一种。★ 与本模组主题天然契合 |
| `ae2:inscriber` | 压印器（processor 系列） |
| `ae2:charger` | 充能器 |
| `ae2:transform` | 转化（水中投掷等，带 circumstance） |
| `ae2:quartz_cutting` | 石英切割刀（切石英/玻璃） |
| `ae2:matter_cannon` | 物质炮弹药 |
| `ae2:crafting_unit_transform` | 合成存储单元升级 |
| `ae2:storage_cell_disassembly` | 存储元件拆解 |

`ae2:entropy` 的 JSON 形状（实测样本）：
```json
{
  "type": "ae2:entropy",
  "mode": "heat",
  "input": { "block": { "id": "minecraft:ice" } },
  "output": { "fluid": { "id": "minecraft:water" } }
}
```
input/output 可以是 `block`（含可选 `properties`）或 `fluid`；output 还可带 `drops` 和 `keepProperties`。

若要**全新**的配方类型（比如"熵变机"专属），则要自己注册 `RecipeType` + `RecipeSerializer`（NeoForge `DeferredRegister`），
并实现 `Recipe<RecipeInput>`（MapCodec + StreamCodec，参考 `EntropyRecipe`）。

### 3.3 新增世界生成

AE2 的陨石（meteorite）就是纯 datapack 驱动的，可作范本：

```
data/<ns>/worldgen/structure/<name>.json      → { "type": "<结构类型 id>", "biomes": "#<tag>", "step": "..." }
data/<ns>/worldgen/structure_set/<name>.json  → placement(random_spread: salt/spacing/separation) + structures
data/<ns>/tags/worldgen/biome/<tag>.json      → 允许生成的生物群系
```

**若沿用原版结构类型**（如 `minecraft:jigsaw`），**完全不用写 Java**。
**若要自定义生成算法**（像 AE2 的陨石那样程序化挖坑），才需要：
- 继承 `net.minecraft.world.level.levelgen.structure.Structure`，实现 `findGenerationPoint`
- 写 `StructureType<T>`（`MapCodec<T> CODEC = simpleCodec(...)`），注册进 `Registries.STRUCTURE_TYPE`
- 结构数据用 `StructurePiece`（AE2 的 `MeteoriteStructurePiece` + `Constants` 里的紧凑 tag 名是很好的范本）

> 注意：`step`、`terrain_adaptation`、`spawn_overrides` 这些字段在新版有变化，写之前先核对 1.21.1 的 codec。

---

## 4. Mixin 策略（本工程当前 **0 个 mixin**）

`entropy_tech.mixins.json` 已就位但**分组全空** —— 这是刻意的。
AE2 的实现类没有给 addon 留 mixin 扩展位，但**社区附属的注入点高度集中**
（`CraftingCPUCluster` / `CraftingService` / `CraftingCpuLogic` / `PatternProviderLogic` /
`CraftingTermMenu` / `MEStorageMenu` / `AEBaseMenu` / `AEBaseScreen` / `CableBus*`）。

**规则**：新增机器/配方/世界生成这三条线**基本完全不需要 mixin**。
只有在"要修改 AE2 既有行为"时才考虑，且必须先扫本机 mods/ 确认冲突。

---

## 5. 目录结构

```
D:\mod creater\mods\entropy_tech\
  ├── build.gradle / settings.gradle / gradle.properties
  ├── gradlew / gradlew.bat / gradle\wrapper\
  ├── build_run.ps1              离线构建脚本
  ├── libs\                      compileOnly 前置（AE2 jar）
  └── src\main\
      ├── java\com\maixr\entropytech\EntropyTech.java
      └── resources\
          ├── META-INF\neoforge.mods.toml
          ├── pack.mcmeta
          ├── entropy_tech.mixins.json
          └── assets\entropy_tech\lang\{en_us,zh_cn}.json
```

**注册表已就位**（`EntropyTech.java`）：`ITEMS` / `BLOCKS` / `BLOCK_ENTITIES` / `CREATIVE_TABS`，
以及一个物品栏标签页 `itemGroup.entropy_tech`（中英双语已写）。

---

## 6. 与既有工程的关系（★ 用户要求：不能破坏原先的）

| 项 | 说明 |
|---|---|
| `skilled craftsmaid` 工程 | **只读引用**了它的 `gradle\wrapper` 和 `_maven` 镜像；**未修改任何文件** |
| 源码共享 | **无**。本工程独立源码树，不引用 `common-src` |
| 构建产物 | 各自独立 `build\libs\` |
| 部署 | 将来两个 jar 可共存（modid 不同：`entropy_tech` vs `skilled_craftsmaid`） |

---

## 7. 下一步（待与用户确认玩法细节后展开）

脚手架已具备立即开工的条件。需要用户拍板的具体玩法设计：
1. 具体加哪些机器？各自功能？
2. "熵变"在本模组里是复用 AE2 的 `ae2:entropy` 配方类型，还是要做全新机制？
3. 世界生成生成什么？在哪些生物群系？沿用原版结构类型还是自定义算法？
4. 是否需要 AE2 终端/界面（决定要不要碰 `ITerminalHost` 那套）。
