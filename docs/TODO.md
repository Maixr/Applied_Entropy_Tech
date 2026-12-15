# 未验证与已知问题

> 约定：✅ = 已由自动化证据（GameTest 名 / 日志行）确认；⚠️ = 代码已改但**未进游戏验证**；❌ = 已知缺陷/未实现。
> 状态刷新：2026-11-12（0.15.0 基线轮）。0.15.0 的 GameTest 基线是 **96 tests / 0 failed**。

## A. 联网与自动化

### A1 ✅ 机制已验证（逐台未覆盖）AE 线缆自动连接
- 历史：先放机器、后接线缆连不上（先线缆后机器可以）。
- 已改：`EntropyTech.registerCapabilities` 给 5 个实体注册 `AECapabilities.IN_WORLD_GRID_NODE_HOST`。
- 证据：`EntropyNetworkGameTest.generatorAndDriveShareOneGrid` 通过（同网多节点）。
- 残留 ⚠️：5 台实体没有**逐台**的连线测试（催化室/繁育仓/占位机只共用同一条注册路径）。

### A2 ✅ ME 接口/样板供应器推入
- 证据：`CatalystRoomItemPushGameTest.capabilityExposesInputSlot` —— 走 `Capabilities.ItemHandler.BLOCK` 取 handler、
  单槽上限 1024、写入落到槽 0，且不污染输出槽。
- 意义：修前若该能力没注册，这条测试会直接红；不再依赖"读内部库存"这种假证据。

### A3 ✅ 输出自动弹出
- 证据：`OutputPushGameTest.pushesIntoAdjacentChest`（5 件原地进箱、槽位清空）与
  `OutputPushGameTest.doesNotPushIntoEmptySide`（朝空气方向零推送）。

### A4 ✅ 输出方向面板 + 存档往返
- 证据：`DirectionalOutputSideGameTest.sidesRoundTripThroughSaveLoad`。
- **本轮修复**：方向配置此前从未写入 NBT，重进世界后回到默认；三台机器改用 `content/OutputSides` 位掩码持久化。
- 残留 ⚠️：面板 GUI 的点击仍需人工看一次（见 `MANUAL-CHECK-0.15.0.md`）。

## B. 供电与贴图

### B1 ✅ 通电贴图切换
- 证据：`CatalystRoomPoweredGameTest.switchesOnWhenGridHasPower`（接创造能量仓 → `isPoweredNow()` 与 `powered` 同真）
  与 `staysOffWithoutPower`（反例：孤立机器不亮）。
- **本轮修复**：三台机器的 `updatePoweredState()` 原来拿字段缓存 `lastPowered = true` 做比较，机器一放下来就通电时
  恒成立 → 永不写状态 → 贴图停在 off。现改为与**方块状态**比对。

### B2 ❌ 两台占位机器的机制
- `entropy_catalyst_room`（1,000,000 FE）、`centrifugal_degradation_room`（200,000 FE）仍只有缓存 + 贴图切换，没有产线逻辑。

## C. 流体

### C1 ✅ 容量与溢出
- 证据：`CatalystRoomCapacityGameTest.capacityFollowsTier`（贫陨 10 B / 富陨 50 B，且两档必须不同）与
  `fillStopsAtCapacity`（一次灌 60 B 只接受 50 B，满后再灌 0）。
- 用户决策保持不变：**旧存档已超量的数据不读档 clamp**。

### C2 ✅ 桶右键注入/抽出
- 证据：`FluidBucketInteractGameTest.fillsDrainsAndRejectsOtherFluid`（水 1000 mB 注入、抽 400 剩 600、抽岩浆反例）。
- 残留 ⚠️：`FluidTankSlot.onClick` 的**鼠标**路径仍需人工点一次（数据层已覆盖）。

## D. 界面与内容

### D1 ⚠️ JEI
- 三个分类未做自动化校验：进游戏看分类是否存在、水槽是否显示水、产物位置是否对齐。

### D2 ⚠️ GuideME
- 18 篇中英页面未做自动化校验：长按 G / 界面「?」是否跳转到对应页、AE2 指南书目录是否有条目。

### D3 ✅ gametest
- 基线：`runGameTestServer` → `96 GAME TESTS COMPLETE` / `All 96 required tests passed`（2026-11-12）。
- 日志确认 `Enabled Gametest Namespaces: [entropy_tech]`，不是"70 tests passed"那种假绿。

## E. 已知设计性遗留

- **E1** 富陨催化室复用贫陨的 GUI 底图（没有独立美术资源）。
- **E2** 催化室正面图标烘焙管线依赖 `tools/BakeFront.java`，改图必须同时更新 `front_base.png` 与图标坐标表。
- **E3** 六面贴图当前只有 `front` 每台独立，其余五面五台共用同一套。
- **E4** `OutputPusher` 与 `MachineItemStorage` 的"输出可被网络抽走"目前无方向限制（六面均可）。

## F. 本轮（0.15.0）发现并修掉的缺陷

| # | 缺陷 | 证据（修前红） | 修法 |
|---|---|---|---|
| F1 | 输出方向配置不持久化（三台机器共用同一份字段，都没写 NBT） | `DirectionalOutputSideGameTest` 红 | 新增 `content/OutputSides`（键 `outputSides`，6 位掩码），三台机器 save/load 接入 |
| F2 | 通电状态首刷失效（`lastPowered` 初值 `true` 让 `powered == lastPowered` 恒成立） | `CatalystRoomPoweredGameTest.switchesOnWhenGridHasPower` 红 | `updatePoweredState()` 改为与方块状态比对；催化室/繁育仓/占位机三处同改 |
| F3 | `flawed_controller` 的 3 张「状态/信号」贴图被染色（与 AE2 原版字节不一致） | `ControllerTextureGameTest.signalLayersMatchAe2Original` 红 | 从 AE2 19.2.18 jar 提取原版逐字节覆盖 |
| F4 | `EntropyAssemblerNetworkGameTest` 把「缓存」与「网络存量」相加（同一份数据）导致误报 400 | 该测试红 | 断言改为只认缓存一个来源，注释写明为什么不能相加 |

## G. 本轮未覆盖（留给下一轮）

- B2 两台占位机器的实际产线逻辑。
- D1 JEI / D2 GuideME 的自动化（需要客户端资源或更重的 harness）。
- A1 五台机器的逐台连线测试。
- E1–E4 的设计性遗留。

## H. 0.15.1（2026-11-14）

### H1 ✅ 反应物槽泄漏修复
- 现象：自动化（ME 接口 / 管道 / 终端）能把繁育仓的活性陨与陨石粉当产物抽走。
- 根因：`MeteorBreedingChamberBlockEntity` 把槽 0..2（反应物）以 `canExtract=true` 暴露给
  `Capabilities.ItemHandler.BLOCK` 与 `MachineItemStorage`；催化室输入槽同病。
- 修法：三处输入槽统一「只进不出」；输出槽保持「只出不进」。
- 证据：`ReactantSlotExtractionGameTest` 2 条通过（繁育仓 3 槽全拒抽 / 催化室槽 0 拒抽）。

### H2 ✅ 离心降解室实现
- 槽位：1 输入 + 14 输出（坐标逐像素量自 GUI 图）+ 5 升级卡槽。
- 供电：每次 1000 FE（= 500 AE），缓存 200,000 FE；需频道。
- 转化：`c:raw_materials/<key>` → `minecraft:raw_<key>` → `c:storage_blocks/<key>` → `minecraft:<key>_block`；
  都不命中则不转化（待机、不消耗）。
- PH：`7 + lg(k)`，k 初值 1、∈[1e-7,1e7]；金属 k/=10、非金属 k*=10；速度 1.5^(±Δ)，tick ∈[1,1200]。
- 产出：3 主 + 50%/25%/10% 加 3/3/5 + 30%/15% 同色系 3/3 + 12.5% 陨石粉。
- 证据：`CentrifugalDegradationRoomGameTest` 3 条（陨铁→粗铁且 PH 下降 / 陨煤使 PH 上升 / 非法输入不动）。
- 0.15.1 GameTest 基线：**101 tests / 0 failed**。

### H3 ⚠️ GUI 像素级待人工
- 双进度条（左条右→左、右条左→右）、PH 指针（沿 y=91 平移）、14 槽 + 玩家背包位置都是按图算的，
  但没有客户端自动化验证。验收项见 `MANUAL-CHECK-0.15.1.md`。
### H4 ✅ 0.15.2：右键打不开界面（0.15.1 的回归）
- 现象：0.15.1 交付后，右键离心降解室毫无反应。
- 根因：`CentrifugalDegradationRoomBlock` 忘了覆写 `useWithoutItem` —— 方块继承 AE2 默认行为，
  既不报错也不写日志，所以 101 条 GameTest 全绿也没抓到（GameTest 只测方块实体层）。
- 修法：照 `CatalystRoomBlock` 的写法，在服务端调 `MenuOpener.open(TYPE, player, locator)`。
- 教训：**「界面能打开」必须进人工验收清单**，自动化测不到。

### H5 ✅ 0.15.2：4 种特殊矿的转化表
- 整合包实测：24/28 种陨孕矿能命中 `c:raw_materials/<key>`（含 `mekanism_utilities` 的
  coal/diamond/emerald/lapis/redstone/quartz/amethyst/fluorite/netherite）。
- 剩 4 种按用户指定写死组合（只替换主产物，概率加成照常加在第一条）：
  - `glowstone` → 9×`minecraft:glowstone_dust` + 1×`mekanism_utilities:golden_redstone`
  - `dyedreamquartz` → 5×`pasterdream:dyedreamquartz` + 1×`minecraft:quartz`
  - `ruby` → 1×`anvilcraft:ruby`
  - `windrunner_crystal` → 1×`pasterdream:windrunner_crystal`
- 目标物品缺失时该条自动跳过（精简测试包没有 mekanism_utilities/anvilcraft/pasterdream）。
### H6 ✅ 0.15.3：界面标题 / 背包偏移 / PH 曲线 / JEI
- **标题不显示**：样式 JSON 缺 `text.dialog_title`。已补 `block.entropy_tech.centrifugal_degradation_room`（左 8 / 上 6）。
- **背包格子上移 2px**：样式里的 `slots.PLAYER_INVENTORY.bottom` 82→80、`PLAYER_HOTBAR.bottom` 24→22（数值越大越靠上）。
- **PH 曲线改为真对数**：原实现 k 乘除 10，界面上每步均匀 ±1；现改为计数 n（非金属 +1、金属 −1），
  `n≥0: ph = 7 + lg(1+n)`，`n<0: ph = 7 − lg(1−n)`，越到后面每次推动越小，且上下对称。
  旧存档 `phK` 会按 `n = 10^(ph−7) − 1` 迁移一次。
- **JEI**：新增 `CentrifugalCategory`（118×54 自制底图 + 输入/输出两格），每个可转化种类一条配方；
  机器方块挂信息页（产出概率 / PH 公式 / 耗电 / 卡槽）。
### H7 ✅ 0.15.4：AE 供电 / 加速卡显示 / PH 副产 / 酸碱提示 / JEI 全产出
- **AE 供电不亮**：`tickingRequest` 只从网络直抽，从不灌内部缓存 → `isPoweredNow()` 恒 false。
  已补 `fillInternalFromGrid()`（与催化室同款）。新增 `powersFromAeNetwork` 测试。
- **加速卡后进度条/悬浮 tick 不变**：`getMaxProgress()` 只算 PH 的 ticks，没算加速卡；
  已改为含加速卡（与 `ticksPerOperation()` 同源）。新增 `speedCardHalvesDisplayedMaxProgress` 测试。
- **PH 影响副产物**：倍率 `1 + |ph−7| / 7`（1..2 倍），乘在 30%/15%/12.5% 上；酸、碱两个方向都提高。
- **陨孕矿物品简介**：新增 `MeteorOreTooltip`，给每个可转化种类加一行「陨生酸性/碱性」
  （金属=酸性、非金属=碱性，与 PH 同源判定）。
- **JEI 全产出**：分类页现在有 1 输入 + 4 输出格（主产物 + 2 个同色系示例 + 陨石粉），
  每格 tooltip 写明数量与概率；底图重画为 142×54。
- **左边进度条**：精灵 (193,0) 原图与右边不是严格镜像（逐列比对差 2–3px），
  已把右精灵水平镜像后写回左精灵区域（现在逐像素零误差）。
### H8 ✅ 0.15.5：JEI 概率数字 + 四台机器合成配方
- **JEI 概率**：不再只写 tooltip 文案。分类页底图改为 192×58，1 输入 + 4 产物槽；
  每个产物槽**正下方直接画概率数字**（100% / 30% / 15% / 12.5%），悬浮再给细节。
- **合成配方**：四台机器（繁育仓 / 贫陨 / 富陨 / 离心室）按用户给的 KubeJS 写法转成原版 JSON，
  落在 `data/entropy_tech/recipe/machine/`；新增 `MachineRecipeGameTest` 遍历 RecipeManager 校验四条 shaped 配方真的加载。
- 0.15.5 基线：**105 tests / 0 failed**。
- 注：测试包（315 mod）里 `meteor_*_smelting` 那批配方会报「找不到 kenergyengineering:nickel_block」等，
  这是精简测试包缺模组导致的既有现象，`Antr开发`（完整包）里能解析。
### H9 ✅ 0.15.6：左进度条 1px 偏移 + JEI 列出全部同族候选
- **左进度条左偏 1px**：精灵实际 24px 宽（193–216 / 224–247），`BAR_W` 写成了 23 → 左条右边缘少 1px。
  改成 24 后左条 54–77、右条 98–121，与用户给的坐标一致。
- **JEI 同色系**：不再用「同色系」一句话带过。现在有两个轮播槽（30% / 15%），
  用 `addItemStacks` 把该族全部可转化成员列进去，循环显示；槽下方直接画 100% / 30% / 15% / 12.5%。
### H10 ✅ 0.15.7：左进度条再右移 1px
- 0.15.6 把 `BAR_W` 从 23 改成 24（精灵真实宽度），右边缘对齐后用户实测仍差 1px。
- 本轮只把 `LEFT_BAR_X` 从 54 改成 55，右条保持 98 不动；两条的填充量仍由同一个 `Math.round(24 × progress)` 决定。
### H11 ✅ 0.15.10：烈焰人燃烧室 = 真 AE 节点（mixin 实现）+ GuideME
- 0.15.9 的"能力 + 外部适配器"能连上线缆，但**节点没进网络**（控制器看不到、CPU 存储不涨）：
  能力是"被问到才创建"的，节点创建时机太晚，AE2 的 pathfinding 一直没把它算进去。
- 现在改成 **mixin 进 `BlazeBurnerBlockEntity`**：方块实体自身 `implements IInWorldGridNodeHost`，
  节点在实体 tick 时就建好；每秒 `updateNeighborsAt` 触发相邻 AE 方块重建连线。
- 占 **1 频道**（`GridFlags.REQUIRE_CHANNEL`），只统计 `node.isActive()` 的燃烧室。
- 数值：普通 +256 B；加热 +1024 B、+2 并行；超级加热 +4096 B、+4 并行；多台叠加。
- 加成仍挂在 `CraftingCPUCluster.getAvailableStorage()/getCoProcessors()` 的 RETURN 上。
- GuideME：新增 `blaze_burner_boost.md` 中英各一篇（`item_ids: create:blaze_burner`）。
- 0.15.10 基线：**107 tests / 0 failed**（含 1K 存储 + 燃烧室 = 1280 B 的端到端断言）。
### H12 ❌ 烈焰人自习室（独立合成 CPU）：能成簇但节点不激活
- 目标（2026-11-15 定）：新方块 = 独立合成 CPU（普通 256B / 加热 1024B+2 / 超级 4096B+4），
  外观照抄烈焰人燃烧室（黑色外框改白色），由「陨石算盘」右键烈焰人燃烧室转化；
  陨石算盘 = 上排木棍 + 下面两排交错 6 个陨矿杂质/纯质。
- 现状：方块继承 CraftingUnitBlock + CraftingBlockEntity 注册成功、单块能成簇（formed=true），
  但节点 isActive()=false、getCpus() 为空。同一测试里 AE2 自己的 1K 存储块 active=true（对照组）。
- 已排除：不是单位类型问题 —— 换成 AE2 的 CraftingUnitType.STORAGE_1K 依然不激活。
- 待查：CraftingCPUCalculator.updateBlockEntities 从各方块实体的 getGridNode() 取网格，
  需要反编译 CraftingBlockEntity.getGridNode()/updateStatus 看"簇形成后接管节点"这一步差在哪。
- 半成品已从注册表摘除（源码留在 content/crafting/），0.15.11 只交付「移除燃烧室节点集成」以防幽灵频道。
### H13 ✅ 0.15.12：陨算盘（物品 + 配方 + 贴图）
- 物品 `entropy_tech:meteor_abacus`（中英 lang、item/generated 模型、16×16 木框算珠贴图）。
- 配方（shaped）：上排 3 木棍，下面两排交错 3 个陨矿杂质 + 3 个纯质：
  `SSS / APA / PAP`（S=stick，A=yunkuang_zazhi，P=pure_yunkuang）。
- 证据：`MeteorAbacusGameTest` 断言注册名与 shaped 配方都能加载；0.15.12 基线 106 tests / 0 failed。

### H14 ⏳ 烈焰人自习室（B 路线：ae2lt 式自定义 CPU）—— 分阶段
- 用户已定：B 路线（不继承 CraftingBlockEntity，自实现 ICraftingCPU + 注入 ICraftingService）；
  外观/渲染照抄烈焰人（外框白色），保留加热；由陨算盘右键烈焰人燃烧室转化（类 Create item_application）；
  数值 256B / 1024B+2 / 4096B+4。
- 阶段：①陨算盘（已完成）②方块+BE（继承 BlazeBurnerBlockEntity 拿加热/渲染）+ 转化配方 ③CPU 引擎
  （自己实现 ICraftingCPU：任务提交/等待/产出 + 通过 mixin 注入 CraftingService.getCpus()/submitJob）。
- 注意：`CraftingCpuLogic` 的构造器要求 `CraftingCPUCluster`，无法直接复用 → ③ 需要自写执行循环。
### H15 ✅ 0.15.13：烈焰人自习室（方块 + 右键转化 + 渲染复用）
- 方块 `entropy_tech:blaze_study_room`：继承 Create 的 `BlazeBurnerBlock`，方块实体继承 `BlazeBurnerBlockEntity`
  → 加热/燃料/小火人渲染全部继承；`storageBytes()/parallel()` 已按档位给出 256 / 1024+2 / 4096+4。
- **转化**：手持陨算盘右键 `create:blaze_burner` → 替换为自习室（保留朝向与加热档位，生存模式消耗 1 个算盘）。
  GameTest `abacusTurnsBurnerIntoStudyRoom` 覆盖：方块替换 / 档位保留 / 算盘消耗 / BE 类型与数值。
- **外观**：模型复用 Create 的 `blaze_cage.obj`，贴图 `blaze_study_room_brazier.png` 由 `blaze_heater_brazier.png`
  逐像素把暗部（luma<60，共 1024 px）改成白色 → 黑色外框变白。客户端注册 Create 的 `BlazeBurnerRenderer` + cutout。
- 0.15.13 基线：107 tests / 0 failed。
- 未完成：③ CPU 引擎（自定义 ICraftingCPU + 注入 CraftingService）、Jade 信息（计算状态/剩余时间）。

### H16 ✅ 0.16.0（2026-11-16）：烈焰人自习室 = 真正的合成 CPU（阶段 A）+ Jade 信息（阶段 B）

#### 做了什么

| 文件 | 职责 | 状态 |
|---|---|---|
| `content/crafting/StudyRoomCraftingLogic.java`（新） | 自写的合成执行引擎：抽料 / 推样板 / 登记等待 / 收产出 / 交付 / 取消 / 存档 | ✅ |
| `content/crafting/BlazeStudyRoomBlockEntity.java`（改） | 加 ME 网格节点（`IInWorldGridNodeHost` + `IActionHost`，`REQUIRE_CHANNEL`）、实现 thunderbolt 的 `ExtendedCraftingCpuCluster` + `ExtendedCraftingCpuClusterProvider`、档位→存储/并行、Jade 数据源 | ✅ |
| `compat/jade/BlazeStudyRoomJadePlugin.java`（新） | Jade 插件：`@WailaPlugin("entropy_tech")` + `IServerDataProvider` + `IBlockComponentProvider`，两行「计算状态 / 剩余时间」 | ⚠️ 服务端已验证，客户端渲染未验证 |
| `EntropyTech.java`（改） | 给 `BLAZE_STUDY_ROOM` 登记 `AECapabilities.IN_WORLD_GRID_NODE_HOST`（不登记就永远连不进网） | ✅ |
| `build.gradle`（改） | 加 `compileOnly files('libs/Jade-1.21.1-NeoForge-15.10.6.jar')` | ✅ |
| `libs/Jade-1.21.1-NeoForge-15.10.6.jar`（新，从 `Antr开发` 复制） | 编译期唯一依赖，不打包 | ✅ |
| `lang/zh_cn.json`、`lang/en_us.json`（改） | 5 个 Jade 文案键 | ✅ |
| `gametest/BlazeStudyRoomCpuGameTest.java`（新） | 4 条验收测试（见下） | ✅ |

#### 技术路线（为什么不复用 AE2 的 CraftingCpuLogic）

- AE2 `CraftingCpuLogic` 的构造器签名是 `CraftingCpuLogic(CraftingCPUCluster)`（反编译源码已确认），
  而 `CraftingCPUCluster` 虽然构造器是 public，但 `markDirty()` → `getCore().saveChanges()` 要求
  `machineSrc` 非空，`machineSrc` 只能由 **package-private** 的 `addBlockEntity(CraftingBlockEntity)` 设置
  → 外部包本质上无法安全构造。所以**自写执行循环**，重活仍用 AE2 公开工具：
  `CraftingCpuHelper.tryExtractInitialItems / extractPatternInputs / calculatePatternPower / reinjectPatternInputs`、
  `CraftingLink`、`CraftingService.addLink`、`ListCraftingInventory`。
- 方块实体必须继续继承 Create 的 `BlazeBurnerBlockEntity`（加热/燃料/小火人渲染都来自它），
  所以不能换 AE 的 BE 基类：自己用 `GridHelper.createManagedNode` 建节点，
  **只**实现 `IInWorldGridNodeHost` + `IActionHost`。
- 出现在终端 CPU 列表靠 thunderbolt 2.0.0 的扩展点：
  BE 实现 `ExtendedCraftingCpuClusterProvider`（thunderbolt 的 `CraftingService` mixin 会从
  `node.getService(...)` 或 `node.getOwner() instanceof ...` 找到它），并实现
  `ExtendedCraftingCpuCluster`；`getCpus()` / `submitJob` / `insert` / `getRequestedAmount` 由 mixin 路由。

#### 证据（0.16.0 基线：**111 tests / 0 failed**）

```
[00:46:47] [main/INFO] [ne.ne.ne.ga.GameTestHooks/]: Enabled Gametest Namespaces: [entropy_tech]
[00:47:14] [Server thread/INFO] [minecraft/GameTestServer]: ========= 111 GAME TESTS COMPLETE IN 10.19 s ======================
[00:47:14] [Server thread/INFO] [minecraft/GameTestServer]: All 111 required tests passed :)
```

（111 = 原有 107 + 新增 4；新增测试逐条对应验收项）

| 测试 | 断言 | 状态 |
|---|---|---|
| `studyRoomJoinsGridAndAppearsAsCpu` | 节点非空、与创造能量仓同网（节点数 ≥ 2）、`isActive()`、`usedChannels ≥ 1`（REQUIRE_CHANNEL 真的生效）、`getCpus()` 里**按对象身份**能找到它 | ✅ |
| `heatLevelScalesStorageAndParallel` | NONE → 256B/0、KINDLED → 1024B/2、SEETHING → 4096B/4，且 `getAvailableStorage()` / `getCoProcessors()` 同步 | ✅ |
| `cpuRunsCraftingJobToCompletion` | 真提交「1 木板 → 4 木棍」：`getJobStatus()` 非空且 totalItems>0、忙时 `getAvailableStorage() == 4096 − plan.bytes()`、完成后网络里正好 4 木棍 / 0 木板、存储释放回 4096、`cpuState()==FINISHED`、`formatMmSs` 6 个用例 | ✅ |
| `cpuCancelReturnsInputsAndGoesIdle` | 提交后 `cancelJob()`：`isBusy()==false`、`getJobStatus()==null`、木板退回网络、存储释放回 1024、`cpuState()==IDLE`、无任务时剩余时间 `-1`（Jade 显示 `--`） | ✅ |

Jade 插件被发现的日志（服务端侧，Jade 会扫描 `@WailaPlugin` 注解）：
```
[00:43:39] [modloading-worker-0/INFO] [sn.ja.Jade/]: Start loading plugin from com.maixr.entropytech.compat.jade.BlazeStudyRoomJadePlugin
[00:43:39] [modloading-worker-0/INFO] [sn.ja.Jade/]: Loaded plugin from com.maixr.entropytech.compat.jade.BlazeStudyRoomJadePlugin in 835.6 µs
```

#### 本轮踩到并写进测试注释的两个真坑

1. **AE2 的库存缓存是快照**：`NetworkCraftingSimulationState` 在 `IActionSource` **没有玩家**时读
   `IStorageService.getCachedInventory()`。刚 insert 完木板立刻 `beginCraftingCalculation`，
   算出来的是「缺料模拟计划」（`plan.simulation()==true`）→ `submitJob` 直接返回 `INCOMPLETE_PLAN`。
   这是第一次跑测试的真实失败现象（`cpurunscraftingjobtocompletion failed ... 提交合成任务失败：INCOMPLETE_PLAN`）。
   修法：测试里插完料等 `CACHE_REFRESH_TICKS = 10` tick，并显式断言 `getCachedInventory().get(木板) >= 1`。
2. **Create 会按燃料把 HEAT_LEVEL 改回去**：`BlazeBurnerBlockEntity.tick()` 在没燃料时每 tick 调
   `updateBlockState()` → `HEAT_LEVEL` 回 NONE。手动设档位**活不过 1 tick**（测试里表现为
   「期望 4096 实际 226」= 256−预留30）。修法：`isCreative = true` 冻结燃料逻辑，**并在冻结之后重新设档位**。

#### ⚠️ 未验证 / 有风险（一律当未完成看待）

1. **⚠️ Jade 的客户端那一半没验证**：GameTest 跑在专用服务端，只走到 `register(IWailaCommonRegistration)`；
   `registerClient` + `appendTooltip` 的两行文本渲染**需要进游戏亲眼确认**（进 `Antr开发` 对着自习室看）。
   数据层（`cpuState()` 三态、剩余时间、`mm:ss` 格式化）已有自动化断言。
2. **⚠️ CPU 列表的「取消」按钮对我们无效**（AE2 源码确认，不是猜）：
   `CraftingCPUMenu.setCPU` 里 `if (c instanceof CraftingCPUCluster)` 才记住 CPU，否则置 null 并发
   `CraftingStatusPacket.EMPTY` → 我们这台在「CPU 列表」页被选中时，逐物品详情面板是空的、
   该页的取消按钮点到的是 null。**真正可用的取消路径**：请求方取消（合成请求/终端侧取消 → `CraftingLink`
   被 cancel → 我们 tick 里检测到并取消）+ 拆方块时自动取消退料。要补「列表页取消」需 mixin
   `CraftingCPUMenu#setCPU` 接受任意 `ICraftingCPU`（本轮没做，避免在没有客户端可验证的情况下改 AE2 核心菜单）。
3. **⚠️ 「剩余时间」是估算**：口径 = 剩余样板次数 ÷ 每 tick 可推样板数（并行+1）÷ 20，封顶 99:59。
   样板供应器把活转给外部机器、机器自己慢慢加工时，估算会偏乐观。
4. **⚠️ 任务持久化没跑「真存档重载」验证**：`StudyRoomCraftingLogic` 会写/读 `studyroom_job`
   （最终产物、剩余量、等待表、内部库存、样板次数、链接），样板解码推迟到 Level 可用时（`prepareForCraftingService` / tick）。
   GameTest 没覆盖「带着任务退出重进」。另外拆方块时优先退回网络，网络不可用才掉落物品实体。
5. **⚠️ 没有 CPU 监视器 / 多方块**：一台自习室 = 一台独立 CPU，多台不叠加存储或并行；
   也不支持 AE2 的 CPU 监视器看进度。
6. **⚠️ 频道依赖网络**：无控制器时走 AE2 的 ad-hoc 频道（8 个），控制器网络里正常占 1 个频道；
   网络没电时 `isActive()` 为假 → CPU 会从列表消失（与 AE2 行为一致，但会被误当 bug）。
7. **⚠️ 档位在任务中途下降**：`getAvailableStorage()` 会把「预留字节」扣掉（可能归零），
   但不打断正在跑的任务（与「实时生效」的取舍：不中断用户的任务）。

---

### H17 ✅ 0.16.1（2026-11-16）：修用户验收报的三个问题（白壳渲染 / Jade 不显示变化 / JEI 查不到配方）

#### 改了什么

| 文件 | 职责 | 状态 |
|---|---|---|
| `assets/entropy_tech/textures/block/blaze_study_room_brazier.png`（重做） | 从 create jar 的 `blaze_heater_brazier.png` 用 System.Drawing 逐像素重做：R,G,B 全 <40 且 A>0 → (235,235,240,原 alpha)，其余零改动 | ✅ |
| `assets/entropy_tech/blockstates/blaze_study_room.json`（改） | 照抄 Create：`"" → entropy_tech:block/blaze_burner/block` | ✅ |
| `assets/entropy_tech/models/block/blaze_burner/*.json`（新，16 个） | 从 create jar 复制 `assets/create/models/block/blaze_burner/` 下全部 16 个 JSON（含 `blaze/` 子目录）；只把 `create:block/blaze_heater_brazier` 槽换成 `entropy_tech:block/blaze_study_room_brazier`；`_soul` 那张仍指向 Create（我们没做灵魂版）；OBJ 仍引用 `create:models/...`（不复制 OBJ） | ✅ |
| `assets/entropy_tech/models/item/blaze_study_room.json`（改） | parent → `entropy_tech:block/blaze_burner/block` | ✅ |
| `assets/entropy_tech/models/block/blaze_study_room.json`（改） | 退化成转发（parent 指新模型），避免旧引用悬空 | ✅ |
| `data/entropy_tech/recipe/item_application/blaze_study_room_from_abacus.json`（新） | Create item_application：槽 0 燃烧室、槽 1 陨算盘 → 自习室；与右键转化并存 | ✅ |
| `content/crafting/BlazeStudyRoomBlockEntity.java`（改） | 新增「客户端同步」：`write/read(clientPacket=true)` 带 `ClientState`/`ClientRemaining`；服务端每 20 tick 比对签名，变了就 `sendData()`；新增 `displayCpuState()`/`displayRemainingSeconds()` | ✅ |
| `compat/jade/BlazeStudyRoomJadePlugin.java`（改） | NBT 键提成 public 常量；`appendTooltip` 首选 server data，拿不到退回读方块实体同步值（两行一定画得出来、每秒会变） | ✅ |
| `gametest/BlazeStudyRoomJadeGameTest.java`（新） | Jade 数据层验收（注册 + NBT 契约 + 状态/剩余时间随任务变化） | ✅ |
| `gametest/BlazeStudyRoomRecipeGameTest.java`（新） | 配方验收（加载 + RecipeWrapper 正序匹配 / 反序不匹配） | ✅ |
| `gradle.properties`（改） | 0.16.0 → 0.16.1 | ✅ |

#### 贴图像素自检（System.Drawing；32×32 = 1024 px）

| 图 | W×H | total | transparent | opaque | 黑像素（R,G,B 全 <40 且 A>0） |
|---|---|---|---|---|---|
| 源 `create:block/blaze_heater_brazier` | 32×32 | 1024 | 619 | 405 | 43 |
| 旧（写坏的） | 32×32 | 1024 | **0** | 1024 | 0 |
| 新 | 32×32 | 1024 | **619** | 405 | 0 |

- `changed = 43`，与原图黑像素数**完全相等**；`alphaDiffPixels = 0`；`unexpectedDiff = 0`
  （和源图逐像素比对：唯一允许的差异就是「源黑 → 235/235/240，alpha 不变」）。
- 透明像素 **619 == 619**：透明区一个没丢（上一轮就丢在这里）。
- 旁证：源图不透明像素 luma 分布（0.299R+0.587G+0.114B）= 20-39:76、40-59:202、60-79:92、80-99:30、100-119:3、120-139:2。
  即「外框」绝大多数是 luma 40~99 的**深灰**而非纯黑，红色池芯的 luma 也落在 40~59。
  按用户指定的保守阈值（每通道 <40）只有 43 px 变白 → 见「未验证/风险」第 1 条。

#### Jade 为什么在 0.16.0 看不到（排查结论）

- 两半注册**都在跑**（不是「只注册了 common」）：`Antr开发` 实例的 `config/jade/plugins.json` 里有
  `"entropy_tech": { "blaze_study_room_status": true }`，而这个开关只会在
  `IWailaClientRegistration.registerBlockComponent(...)` 被调用时才被写出来（Jade 的 `tryAddConfig`）；
  日志里也有 `Start loading plugin from com.maixr.entropytech.compat.jade.BlazeStudyRoomJadePlugin`。
- 两端键名一致（都来自 `ServerData.INSTANCE` 写的 `state`/`remaining`）。
- 剩下唯一没被证明的环节是 Jade 自己的 server data 传输（客户端按 id 请求 → 服务端
  `getBlockNBTProviders` 命中 → 回包 → `verifyData` 过了才合并进 accessor）。这一环断了客户端拿到的是空 tag，
  老代码 `if (!data.contains(KEY_STATE)) return;` 就整块不显示 —— 与用户描述吻合，但**没在客户端复现**（见风险 2）。
- 0.16.1 的修法：不再把「能不能显示」押在那一环上。方块实体每秒把两个数同步到客户端
  （`sendData()` → `write(clientPacket=true)`）；Jade 客户端组件优先用 server data，拿不到就用方块实体那份。

新增测试 `BlazeStudyRoomJadeGameTest.jadeDataFollowsJobState`（专用服务端上能跑的那一半）：
1. `WailaCommonRegistration.getBlockNBTProviders(block, be)` 里能找到
   `BlazeStudyRoomJadePlugin.ServerData.INSTANCE` —— **服务端注册确实生效**；
2. 用真实 `BlockAccessorImpl` 调 `appendServerData`，断言写出的 `state`/`remaining` 存在且值正确；
3. 提交任务后 `cpuState()==RUNNING`、`estimatedRemainingSeconds()==1`（>0，Jade 显示 `00:01`）；
   取消后变 `IDLE`/`-1`（Jade 显示 `--`）—— 这就是「会不会变」的自动化断言。

#### JEI 配方（文件内容）

```json
{
  "type": "create:item_application",
  "ingredients": [
    { "item": "create:blaze_burner" },
    { "item": "entropy_tech:meteor_abacus" }
  ],
  "results": [
    { "id": "entropy_tech:blaze_study_room" }
  ]
}
```

- 反编译确认 Create 的 `ItemApplicationRecipe.getMaxInputCount() == 2`，且
  `matches` 就是 `getProcessedItem().test(inv.getItem(0)) && getRequiredHeldItem().test(inv.getItem(1))`
  → 槽 0 = 被加工物（燃烧室）、槽 1 = 手持物（陨算盘），**不能加第三项**。
- 新增测试 `BlazeStudyRoomRecipeGameTest.itemApplicationRecipeLoadsAndMatches`：配方被
  `RecipeManager` 加载 → 是 `ItemApplicationRecipe` → 原料 2 项 → `RecipeWrapper（槽0=燃烧室、槽1=陨算盘）matches == true`、
  反序 `false`、产物是 `entropy_tech:blaze_study_room`。

#### 证据（0.16.1 基线：**113 tests / 0 failed**）

```
[01:34:06] [Server thread/INFO] [minecraft/GameTestServer]: ========= 113 GAME TESTS COMPLETE IN 10.65 s ======================
[01:34:06] [Server thread/INFO] [minecraft/GameTestServer]: All 113 required tests passed :)
```

113 = 原有 111 + 新增 2（`jadeDataFollowsJobState`、`itemApplicationRecipeLoadsAndMatches`），
**没有改动任何已有测试**。日志：`build/gametest_0161.log`（27718 行）；Gradle 末行：

```
BUILD SUCCESSFUL in 2m 1s
```

部署：`entropy_tech-0.16.1-neoforge+mc1.21.1.jar` → `D:\.minecraft\versions\Antr开发\mods`，
该目录现在只剩这一个 `entropy_tech-*.jar`。

#### ⚠️ 未验证 / 有风险（一律当未完成看待）

1. **⚠️「黑框变白」的范围**：按用户给的保守阈值（每通道 <40）只有 43/405 个不透明像素变白，
   外框大部分仍是深灰（luma 40~99）。若要整框发白，得放大阈值（例如每通道 <60，
   或 luma<60 但排除红）—— 那是用户明确禁止的「亮度映射」，本轮**没有**自行放大。
2. **⚠️ Jade 客户端显示仍未进游戏确认**：GameTest 只跑到服务端。`registerBlockComponent` 那一半、
   两行文本的实际渲染、Jade server data 传输到底通不通，要进 `Antr开发` 对着自习室看一眼。
   本轮把「显示」改成不依赖传输，但**没有在客户端复现过原故障** → 根因只能算「最可疑的一环」，不是已证实的根因。
3. **⚠️ 模型/渲染层未进游戏确认**：`blaze_burner/block.json` 没有 `render_type`（与 Create 一致），
   我们靠 `ItemBlockRenderTypes.setRenderLayer(block, cutout())`。若进游戏发现透明区发黑/发白，
   再加 `"render_type": "minecraft:cutout"` 到模型里。
4. **⚠️ JEI 界面未验证**：只能确认配方进了 `RecipeManager`，且 Create 的
   `com.simibubi.create.compat.jei.category.ItemApplicationCategory` 在 create jar 里；
   JEI 里实际能否查到、图标/槽位是否正确，要进游戏看。
5. **⚠️ 新增的每秒同步只做了定性判断**：`sendData()` 走 `ServerChunkCache.blockChanged(pos)`，
   只发给追踪该位置的玩家，且只在「状态或剩余秒真的变了」时才发；多台自习室的带宽开销没实测。
6. **⚠️ 新测试对 Jade 有运行时依赖**：`BlazeStudyRoomJadeGameTest` 直接 import Jade API。
   `run/gameTestServer/mods` 里有 Jade（315 个 mod）所以能跑；若在没有 Jade 的环境跑 GameTest，
   这个测试类会因找不到类而报错（不是产品代码问题）。

### H18 ✅ 0.16.6（2026-11-16）：终端「合成状态」看不到逐物品明细 / 取消按钮无效

#### 用户报障

在合成终端里点「合成状态」选中烈焰人自习室这台 CPU 时：**只有总进度，逐物品列表空白，取消按钮点了没反应**。
（0.16.5 基线 113 tests 全绿，但这条路径没有测试覆盖过。）

#### 根因（AE2 19.2.18 反编译源码 + javap 实证，不是猜）

`appeng/menu/me/crafting/CraftingCPUMenu#setCPU(ICraftingCPU)` 只认一种 CPU：

```java
if (c instanceof CraftingCPUCluster) { this.cpu = (CraftingCPUCluster) c; /* 登记明细 + 加监听 */ }
else { this.cpu = null; sendPacketToClient(new CraftingStatusPacket(containerId, CraftingStatus.EMPTY)); }
```

- 我们的自习室（`BlazeStudyRoomBlockEntity implements ExtendedCraftingCpuCluster`）**必然**不是
  `CraftingCPUCluster`（它继承 Create 的 `BlazeBurnerBlockEntity`）→ 走 `else` → 客户端只收到
  `CraftingStatus.EMPTY` → 明细列表空 → `CraftingCPUScreen.render` 里
  `cancel.active = !getVisualEntries().isEmpty()` 恒为 false（按钮灰的）。
- 服务端 `cancelCrafting()` 是 `else if (this.cpu != null) this.cpu.cancelJob();` —— `cpu` 恒 null，
  所以即使按钮能点也到不了 `cancelJob()`。

#### 改动文件

| 文件 | 改动 |
|---|---|
| `content/crafting/StudyRoomCraftingLogic.java`（改） | 新增 `buildStatus()` / `buildStatusEntries()`：逐物品 已存/进行中/待处理 + 进度/时间/挂起，口径对齐 AE2 `CraftingStatus.create(...)` |
| `content/crafting/BlazeStudyRoomBlockEntity.java`（改） | 新增 `buildCraftingStatus()` / `isCantStoreItems()` / `isJobSuspended()` / `setJobSuspended(boolean)`（给 mixin 与测试用） |
| `mixin/CraftingCPUMenuStudyRoomMixin.java`（新） | 注入 `CraftingCPUMenu` 的 `setCPU` / `broadcastChanges` / `cancelCrafting` / `toggleScheduling` / `removed` |
| `resources/entropy_tech.mixins.json`（改） | mixins[] 加 `CraftingCPUMenuStudyRoomMixin` |
| `gametest/BlazeStudyRoomCpuGameTest.java`（改） | 新增 2 条测试 + 明细断言工具（未改动任何既有测试） |
| `gradle.properties`（改） | 0.16.5 → 0.16.6 |

#### mixin 注入点（类 / 方法 / At / required）

| 目标（`appeng.menu.me.crafting.CraftingCPUMenu`） | 方法 | At | cancellable | 生效条件 |
|---|---|---|---|---|
| `setCPU(Lappeng/api/networking/crafting/ICraftingCPU;)V` | `@Inject` | HEAD | ✔ | 参数 `instanceof BlazeStudyRoomBlockEntity`：自己造 `CraftingStatus` + 推 `CraftingStatusPacket`，然后 `ci.cancel()` |
| `broadcastChanges()V` | `@Inject` | HEAD | ✘ | 仅当 `@Unique` 缓存非空（= 自己接管过）才补推；每 0.5s 或指纹变化时推一包全量 |
| `cancelCrafting()V` | `@Inject` | HEAD | ✔ | 仅当自己接管 + 服务端：`cancelJob()`；客户端不拦（原版仍发 `sendClientAction`） |
| `toggleScheduling()V` | `@Inject` | HEAD | ✔ | 仅当自己接管 + 服务端：走 `setJobSuspended(!isJobSuspended())` |
| `removed(Lnet/minecraft/world/entity/player/Player;)V` | `@Inject` | HEAD | ✘ | 清 `@Unique` 缓存 |

- 配置文件 `entropy_tech.mixins.json` 里 `required: true`、`injectors.defaultRequire: 1` →
  **任一个注入点找不到目标就启动失败**（不允许静默失效）。
- 运行时实证（测试日志）：`Mixing CraftingCPUMenuStudyRoomMixin from entropy_tech.mixins.json into
  appeng.menu.me.crafting.CraftingCPUMenu`，5 个注入器全部 apply；`@Mixin(CraftingCPUMenu.class)`
  用的是 Class 引用（javap：`value=[class Lappeng/menu/me/crafting/CraftingCPUMenu;]`），不是字符串。

#### 「不影响原生 CraftingCPUCluster」的依据

1. `setCPU` 的 HEAD 注入只有 `instanceof BlazeStudyRoomBlockEntity` 一条判定；
   **其它任何 CPU（含 `CraftingCPUCluster`）与 `null` 都不调用 `ci.cancel()`** → 原版方法体一字不改执行。
2. 原版那几个私有字段（`cpu` / `incrementalUpdateHelper` / `cachedSuspend` / 监听器）我们
   **一个都没碰**（不 `@Shadow`、不写）。我们推的是全量包（`fullStatus=true`），客户端在全量时
   丢弃旧表重建，和原版增量协议互不相干。
3. 切走（`setCPU(别的CPU)`）时先清 `@Unique` 缓存，之后 `cancelCrafting` / `toggleScheduling` /
   `broadcastChanges` 全部回到「缓存为空 → 立刻 return」的原版路径。
4. 测试 `craftingStatusMenuCancelReachesCancelJob` 里专门验了这一条：切到别的 CPU 再点取消，
   自习室任务必须**还在**、也不许调用别人的 `cancelJob()`。
5. 测试环境是 315 个 mod 的真实整合包，其中 `molecularmanipulator` 也 mixin 了同一个
   `CraftingCPUMenu`（`molecularmanipulator$refreshChangedJob`），`appliedenhancements` /
   `chexsonsaeutils` mixin 了 `CraftingStatus` —— 全部 coexist，115 tests 全绿。

#### 三列数据的口径（与 AE2 `CraftingCpuLogic` 的同名查询一一对应）

| 界面列 | 界面 tooltip | 本引擎取数 | AE2 原版取数 |
|---|---|---|---|
| 已存 stored | `FromStorage` | `inventory`（已抽出、等样板吃） | `getStored(what)` |
| 进行中 active | `Crafting` | `waitingFor`（样板已推、等回流，含提交时 `plan.emittedItems()`） | `getWaitingFor(what)` |
| 待处理 pending | `Scheduled` | `tasks` 剩余次数 × 每个产出 | `getPendingOutputs(what)`（同样不乘 amountPerUnit） |

三列全 0 的条目会被丢掉（客户端 `isDeleted()` 的语义），料被吃掉后不会留在列表里显示 0/0/0。

#### 新增测试（113 → 115，未改动任何既有测试）

1. `craftingStatusShowsPerItemDetails`：网络里 1 根原木 + 两条样板（原木→4 木板、木板→4 木棍），
   目标 4 木棍，供应器「收下样板但永不回流」。
   - **阶段 1（提交后同一 tick）**：明细非空；逐项与 `plan.usedItems()/emittedItems()/patternTimes()`
     完全一致；硬编码抽查 原木 stored=1、木板 pending=4、木棍 pending=4、木棍 active=0；
     条目数 == 非空物品数（过滤 0/0/0）。
   - **阶段 2（5 tick 后，第一条样板已推出）**：原木条目消失；木板 stored=0、active≥4、pending=0；
     木棍仍 pending=4。
   - 另外把 `CraftingStatusPacket` 真的 encode→decode 一次，逐条比对 what/stored/active/pending
     （客户端收到的就是这份包）。
2. `craftingStatusMenuCancelReachesCancelJob`：提交一个永不完结的任务 → 构造
   `new CraftingCPUMenu(TYPE, 42, mockPlayer.getInventory(), studyRoomBE)`（宿主用自习室方块实体；
   它不是 `CraftingBlockEntity`，构造器不会自动 setCPU）→ 反射调 protected 的 `setCPU(be)`
   → `menu.cancelCrafting()` → 断言 `isBusy()==false` 且 `getJobStatus()==null`；
   中间还插入「切到别的 CPU 再取消」的子步骤验不劫持。

#### 证据（0.16.6 基线：**115 tests / 0 failed**）

测试日志 `build/gametest_0166.log` 末两行原文：

```
[17:00:14] [Server thread/INFO] [minecraft/GameTestServer]: ========= 115 GAME TESTS COMPLETE IN 11.62 s ======================
[17:00:14] [Server thread/INFO] [minecraft/GameTestServer]: All 115 required tests passed :)
```

115 = 原 113 + 本轮新增 2。构建日志 `build/build_0166.log` 末行：`BUILD SUCCESSFUL in 19s`。
产物自检：jar 内 `appeng/ com/simibubi/ com/moakiee/ net/pedroksl/ net/minecraft/` 前缀条目均为 **0**；
mixin 包下 7 个 class = 主配置 6 条 + `entropy_tech_extendedae.mixins.json` 1 条（exact match）；
`META-INF/neoforge.mods.toml` 里 `version="0.16.6"`。

部署：`entropy_tech-0.16.6-neoforge+mc1.21.1.jar` → `D:\.minecraft\versions\Antr开发\mods`，
该目录现在只剩这一个 `entropy_tech-*.jar`（0.16.5 已删）；源/目标 SHA-256 一致
（`A13FE80D…BA4946F`）。没有动 `Antr021`。

#### ⚠️ 未验证 / 有风险（一律当未完成看待）

1. **⚠️ 客户端界面没进游戏确认**：GameTest 只跑专用服务端。明细列表在
   `CraftingStatusScreen` 里实际画出来、取消按钮变亮并能点、暂停按钮文案切换，
   **都要进 `Antr开发` 对着自习室点一次合成状态才算验完**。自动化能证明的只有：
   「服务端算出的明细数值正确」「这些数值能编解码成 `CraftingStatusPacket`（客户端用的就是它）」
   「菜单取消动作能到达 `cancelJob()`」。
2. **⚠️ 客户端动作包那一跳没被自动化覆盖**：`CraftingCPUMenu.cancelCrafting()` 客户端 → `sendClientAction`
   → 服务端 `receiveClientAction` 这一段是 AE2 现成的（未改动），测试是直接调服务端菜单方法；
   真实点按钮还多一跳网络。代码上没改这条链路，但没有自动化证明。
3. **⚠️ 0.5 秒全量刷新频率未实测带宽**：`broadcastChanges` 里「指纹变了立刻推、否则每 10 tick 补一包」。
   条目多（几十种物品）时每 0.5 秒一包，量级与 AE2 平时推状态相近，但没有实测；若觉得开销大，
   把 `ENTROPYTECH_STATUS_REFRESH_TICKS` 调大即可（代价是 ETA 跳动变粗）。
4. **⚠️ serial 用的是下标、依赖 `fullStatus=true`**：客户端在非全量包时会按 serial 合并。
   我们每次都发全量，所以安全；**若将来改成增量包必须先做稳定 serial**，否则列表会串行。
5. **⚠️ 与其它也 mixin `CraftingCPUMenu` 的模组共存只在本地整合包验过**：本轮测试环境里有
   `molecularmanipulator`（同注入 `CraftingCPUMenu`），跑通了；换整合包/换 AE2 版本需重验。
   AE2 升级若改了 `setCPU` 名字或签名，`defaultRequire: 1` 会让游戏启动直接失败（这是刻意选的：
   宁可启动就炸，也不要静默失效让界面继续空白）。
6. **⚠️ 我们接管后原版的「挂起」语义不完全等价**：原版 `CraftingCpuLogic.isJobSuspended()` 与我们的
   `StudyRoomCraftingLogic.isJobSuspended()` 语义一致（`hasJob && suspended`），但
   `setJobSuspended` 的持久化在任务 NBT 里（`suspended`），**没有单独测「挂起后存档再读」**。
7. **⚠️ `CraftingStatus.EMPTY` 只在「切到 null」时补发**：切换到另一台原生 CPU 时由原版自己推状态，
   我们不插手；这条路径没有专门测试。

---

## 0.17.0（2026-11-25）：机器加工配方 → 数据驱动（datapack recipe）

### 一句话

贫陨/富陨催化室、离心降解室、陨石繁育仓的**加工配方**从 Java 硬编码搬进
`data/entropy_tech/recipe/*.json`（59 个文件），每条都有 `entropy_tech:<文件名>` 的 id，
可被数据包同路径覆盖、可被 KubeJS `remove({id:...})` 删除；
机器与 JEI 都改为查 `RecipeManager`，**旧硬编码表保留为回退**（一条 JSON 都没有时机器仍按旧表工作，存档不会停产）。

### 三个新配方类型（type 与 serializer 同名）

| type（JSON 的 `"type"`） | 注册位置 | 机器 | 文件前缀 |
|---|---|---|---|
| `entropy_tech:catalyst_room` | `registry/EntropyRecipes` | 贫陨 / 富陨催化室 | `catalyst_room_poor_meteor_*` / `catalyst_room_rich_meteor_*` |
| `entropy_tech:centrifugal_degradation` | 同上 | 离心降解室 | `centrifugal_degradation_meteor_*` |
| `entropy_tech:meteor_breeding_chamber` | 同上 | 陨石繁育仓 | `meteor_breeding_chamber_living_yunkuang` |

> 贫/富共用同一个 type + `tier` 字段（`"poor"` / `"rich"`）——两台机器机制相同，只是矿池与能耗不同。

### 字段说明

#### `entropy_tech:catalyst_room`

| 字段 | 类型 | 必填 | 含义 / 0.16.9 原值 |
|---|---|---|---|
| `tier` | `"poor"` / `"rich"` | 是 | 哪一档 |
| `order` | int | 否（1000） | **抽取顺序**：档位内按 (order, 配方 id) 升序逐条掷骰 |
| `output` | 物品栈 | 是 | 该矿（`entropy_tech:meteor_*`，count 1） |
| `chance` | 0..1 | 否（0.15） | 每次判定的基础概率（原 `BASE_CHANCE`） |
| `energy` | long | 否（档位值） | 每次操作 AE：贫陨 100 / 富陨 800（原 `CatalystTier.energyPerOperation`） |
| `time` | int | 否（100） | 基础 tick（原 `BASE_TICKS`） |

`order` 必须写对：抽取是「按顺序掷骰、先中者得」，某种矿的实际概率 =
`chance × Π(前面每条都没中)` —— 顺序变了分布就变。迁移时把旧矿池顺序逐条写进 `order`，
测试 `catalystRoomOrderAndChancesMatchLegacyPool` 守着（KubeJS 新加的矿默认 order=1000 排最后）。

#### `entropy_tech:centrifugal_degradation`

| 字段 | 必填 | 含义 / 原值 |
|---|---|---|
| `input` | 是 | Ingredient（陨孕矿） |
| `family` | 否 | 材质族，同族共享「同色系 +3」奖励；空串 = 自成一族（原 `FAMILIES`） |
| `outputs` | 是 | 候选列表，见下（原 `SPECIAL` + `resolve()` 的标签链） |
| `chances` | 否 | 副产物概率对象，缺省 = 0.16.9 常量（0.50/0.25/0.10 各 +3/+3/+5；30%/15% 各 +3；12.5% 陨石粉） |
| `energy` | 否（500） | 每次 AE（原 `AE_PER_OPERATION` = 1000 FE / 2） |
| `time` | 否（100） | 基础 tick（原 `BASE_TICKS`；PH 与加速卡在此基础上再算） |

`outputs[k]`：`{"item": id}` 或 `{"tag_id": "c:raw_materials/x"}` + `count` + 可选 `bonus`。

- 按顺序取**第一个能解析出物品**的候选当主产物（数量 = 该条 `count`）；
- 主产物之后 `"bonus": true` 的条目 = 固定组合副产物（荧石 = 荧石粉 9 + 荧石金粉 1）；
- **标签字段叫 `tag_id` 不叫 `tag`**：Almost Unified 这类统一器会把配方 JSON 里任何 `{"tag": ...}`
  改写成它的「官方」物品（本机实测：`c:raw_materials/zinc` 的两个成员被改写成 create 那个），
  那样「取标签里第一个物品」的旧语义就被整合包悄悄改掉了。换字段名后统一器认不出，
  标签仍在运行时解析，与 0.16.9 `CentrifugalOreData.firstFromTag` 逐位一致。

#### `entropy_tech:meteor_breeding_chamber`

`input`（被消耗的原料）/ `catalyst`（催化物，不消耗）/ `output` / `rules` / `energy`（100）/ `time`（100）。
`rules` 就是旧公式的参数：`min_chance` 0.25、`linear_start` 10、`linear_end` 64、`max_chance` 1.0、
`parallel_threshold` 64、`parallel_exponent` 3.0、`parallel_max` 64
（`BreedingRules.DEFAULT` 是旧公式逐字实现，不是把结果抄一遍）。

### 全部新 id（59 条，id = `entropy_tech:<文件名>`）

催化室·贫陨（15）：

```
entropy_tech:catalyst_room_poor_meteor_iron
entropy_tech:catalyst_room_poor_meteor_copper
entropy_tech:catalyst_room_poor_meteor_tin
entropy_tech:catalyst_room_poor_meteor_lead
entropy_tech:catalyst_room_poor_meteor_silver
entropy_tech:catalyst_room_poor_meteor_nickel
entropy_tech:catalyst_room_poor_meteor_zinc
entropy_tech:catalyst_room_poor_meteor_aluminum
entropy_tech:catalyst_room_poor_meteor_coal
entropy_tech:catalyst_room_poor_meteor_redstone
entropy_tech:catalyst_room_poor_meteor_lapis_lazuli
entropy_tech:catalyst_room_poor_meteor_certus_quartz
entropy_tech:catalyst_room_poor_meteor_amethyst
entropy_tech:catalyst_room_poor_meteor_quartz
entropy_tech:catalyst_room_poor_meteor_glowstone
```

催化室·富陨（14）：

```
entropy_tech:catalyst_room_rich_meteor_gold
entropy_tech:catalyst_room_rich_meteor_osmium
entropy_tech:catalyst_room_rich_meteor_titanium
entropy_tech:catalyst_room_rich_meteor_tungsten
entropy_tech:catalyst_room_rich_meteor_uranium
entropy_tech:catalyst_room_rich_meteor_naquadah
entropy_tech:catalyst_room_rich_meteor_draconium
entropy_tech:catalyst_room_rich_meteor_diamond
entropy_tech:catalyst_room_rich_meteor_emerald
entropy_tech:catalyst_room_rich_meteor_ruby
entropy_tech:catalyst_room_rich_meteor_fluorite
entropy_tech:catalyst_room_rich_meteor_dyedreamquartz
entropy_tech:catalyst_room_rich_meteor_netherite
entropy_tech:catalyst_room_rich_meteor_windrunner_crystal
```

离心降解室（29）：

```
entropy_tech:centrifugal_degradation_meteor_iron
entropy_tech:centrifugal_degradation_meteor_copper
entropy_tech:centrifugal_degradation_meteor_tin
entropy_tech:centrifugal_degradation_meteor_lead
entropy_tech:centrifugal_degradation_meteor_silver
entropy_tech:centrifugal_degradation_meteor_nickel
entropy_tech:centrifugal_degradation_meteor_zinc
entropy_tech:centrifugal_degradation_meteor_aluminum
entropy_tech:centrifugal_degradation_meteor_coal
entropy_tech:centrifugal_degradation_meteor_redstone
entropy_tech:centrifugal_degradation_meteor_lapis_lazuli
entropy_tech:centrifugal_degradation_meteor_certus_quartz
entropy_tech:centrifugal_degradation_meteor_amethyst
entropy_tech:centrifugal_degradation_meteor_quartz
entropy_tech:centrifugal_degradation_meteor_glowstone
entropy_tech:centrifugal_degradation_meteor_gold
entropy_tech:centrifugal_degradation_meteor_osmium
entropy_tech:centrifugal_degradation_meteor_titanium
entropy_tech:centrifugal_degradation_meteor_tungsten
entropy_tech:centrifugal_degradation_meteor_uranium
entropy_tech:centrifugal_degradation_meteor_naquadah
entropy_tech:centrifugal_degradation_meteor_draconium
entropy_tech:centrifugal_degradation_meteor_diamond
entropy_tech:centrifugal_degradation_meteor_emerald
entropy_tech:centrifugal_degradation_meteor_ruby
entropy_tech:centrifugal_degradation_meteor_fluorite
entropy_tech:centrifugal_degradation_meteor_dyedreamquartz
entropy_tech:centrifugal_degradation_meteor_netherite
entropy_tech:centrifugal_degradation_meteor_windrunner_crystal
```

陨石繁育仓（1）：

```
entropy_tech:meteor_breeding_chamber_living_yunkuang
```

### 怎么魔改

- **数据包覆盖**：在自己的数据包里放 `data/entropy_tech/recipe/<同名>.json`（同 id 更高优先级覆盖）。
- **KubeJS 删除**：`ServerEvents.recipes(event => event.remove({ id: 'entropy_tech:centrifugal_degradation_meteor_nickel' }))`
- **KubeJS 新增**：`event.custom({ type: 'entropy_tech:catalyst_room', tier: 'rich', order: 99, output: { id: 'entropy_tech:meteor_iron', count: 1 }, chance: 0.2, energy: 800, time: 100 })`
  （schema 就是标准 Codec，字段名见上表；离心配方的候选写 `{"item": ...}` / `{"tag_id": ...}`）。
- **生效时机**：`/reload` 后机器下一 tick 就查到新配方；JEI 在配方同步后重建面板。
- **删光了会怎样**：该类型一条配方都没有时，机器自动回退 0.16.9 的硬编码表
  （`CatalystOrePool` / `CentrifugalOreData` / 旧公式），存档里的机器不会停产。

### 数值零变化的对照（旧表 vs 新 JSON）

| 项 | 0.16.9 硬编码 | 0.17.0 JSON / 默认值 | 守住它的测试 |
|---|---|---|---|
| 贫陨矿池顺序与概率 | `CatalystOrePool.IRON_TIER`（15 种，每种 15%） | 15 个 JSON，`order` 0..14 逐位相同、`chance` 0.15 | `catalystRoomOrderAndChancesMatchLegacyPool` |
| 富陨矿池顺序与概率 | `CatalystOrePool.DIAMOND_TIER`（14 种，每种 15%） | 14 个 JSON，`order` 0..13、`chance` 0.15 | 同上 |
| 期望槽加成 | `+2%/个`，上限 100% | 机器机制保留（`BONUS_PER_ITEM`），基础值来自 `chance` | `chanceFor()` 语义未改 |
| 催化室能耗 / tick | 贫陨 100 AE、富陨 800 AE；100 tick | 每条 JSON 显式写 `energy` / `time` | `catalystRoomOrderAndChancesMatchLegacyPool` |
| 离心：普通矿映射 | 标签链 → 直名 → 方块，主产物 3 个 | 每个 key 一条 JSON，候选链相同、count 3 | `centrifugalRecipesMatchLegacyTable` |
| 离心：特殊组合 | 荧石 荧石粉9+荧石金粉1；染梦 染梦石英5+石英1；红宝石 1；风行者水晶 1 | 逐条写进对应 JSON 的 `outputs`（`bonus`） | 同上（特殊组合逐条比对 item+count） |
| 离心：材质族 | `FAMILIES` 6 族 | 每条 JSON 的 `family` 字段（29×29 全配对校验） | `centrifugalFamiliesMatchLegacy` |
| 离心：能耗 / tick | 500 AE（1000 FE/2）；100 tick | 每条 JSON `energy` 500 / `time` 100 | `centrifugalRecipesMatchLegacyTable` |
| 离心：副产物概率 | 0.50/0.25/0.10 各 +3/+3/+5；30%/15% 各 +3；12.5% | `chances` 缺省 = `CentrifugalChances.DEFAULT`（同值） | 同上（每条 recipe 的 chances 必须等于 DEFAULT） |
| 繁育仓：概率/并行 | total&lt;10 → 25%；10..64 线性到 100%；&gt;64 → 100%；并行 (total/64)^3 上限 64 | `rules` 参数化（`BreedingRules` 逐字实现旧公式） | `breedingRecipeMatchesLegacyFormula`（total 0..300 逐点比对） |
| 繁育仓：能耗 / tick | 100 AE / 100 tick | JSON `energy` 100 / `time` 100 | 同上 |

### 测试 / 构建 / 部署

- 构建：`gradlew.bat build --offline --no-daemon` → `BUILD SUCCESSFUL`，产物
  `entropy_tech-0.17.0-neoforge+mc1.21.1.jar`（1,082 KB；jar 内 `appeng/`、`com/simibubi/`、
  `com/moakiee/`、`net/pedroksl/`、`net/minecraft/` 前缀均为 0）。
- GameTest `build/gametest_0170final.log` 末两行原文：

  ```
  [22:27:55] [Server thread/INFO] [minecraft/GameTestServer]: ========= 129 GAME TESTS COMPLETE IN 11.06 s ======================
  [22:27:55] [Server thread/INFO] [minecraft/GameTestServer]: All 129 required tests passed :)
  ```

  118 → 129：新增 11 条在 `gametest/MachineRecipeDataGameTest.java`（**没有改动任何既有测试**）。
- 部署：`entropy_tech-0.17.0-neoforge+mc1.21.1.jar` → `D:\.minecraft\versions\Antr开发\mods`，
  该目录其它 `entropy_tech-*.jar` 已删（0.16.9 移除）；源/目标 SHA-256 一致
  （`78B56F70C6CC240A85F802F38849BA60B1E602888E835919B177D01879B16048`）。`Antr021` 未动。

### ⚠️ 未验证 / 风险（一律当未完成看待）

1. **⚠️ JEI 面板没进游戏确认**：GameTest 只跑专用服务端，JEI 是客户端。代码侧已改成遍历
   `RecipeManager`（`EntropyJeiPlugin#registerMachineRecipes`），但「进 JEI 实际看到 15/14/29/1 条、
   槽位与底图对齐、轮播槽正常」**必须进客户端看一眼**。
2. **⚠️ 客户端配方同步只做了 codec 往返**：新增 `recipeStreamCodecsRoundTrip` 覆盖三条 streamCodec
   的 encode→decode，但真正的 `ClientboundUpdateRecipesPacket` 路径没有客户端参与。
3. **⚠️ 催化室改成「一个周期抽一次」**：0.16.9 是每 tick 重抽一次再丢弃，现在周期开始时抽一次
   （装不下/抽不到就在下一 tick 重抽）。产出分布相同，但 RNG 消耗序列与旧版不同。
4. **⚠️ 催化室并行时的能耗记账**：配方 `energy` 按「本周期抽中的那条」计费，并行沿用同一数值
   （与 0.16.9 的 `cost × parallel` 记账一致）。若数据包给同档不同矿写了不同 `energy`，
   并行记账会取本周期那一条，误差在 1 个周期的粒度内。
5. **⚠️ 回退路径只在 GameTest 里「屏蔽配方」验过**：`catalystRoomFallsBackWhenRecipesRemoved` 用
   `RecipeManager.replaceRecipes` 临时移除催化剂配方后抽 200 次并还原；真实数据包把整个类型删光的
   存档没有单独进游戏验。
6. **⚠️ `CentrifugalOreData` 仍被两处使用**：物品 tooltip（`MeteorOreTooltip`，拿不到 Level）与回退路径。
   数据包删掉某个矿的配方后，tooltip 仍会显示「可转化」。
7. **⚠️ 本机整合包里 `nickel` / `lapis_lazuli` 没有对应粗矿标签**：旧表本来就不转化
   （`isConvertible=false`），新 JSON 也解析不出 —— 行为一致，但这两条配方在本整合包是「存在但空转」；
   换整合包若有 `c:raw_materials/nickel` 会自动开始工作（测试按「旧表解析不出 ⇒ 新配方也不许解析出」守）。
8. **⚠️ 催化室界面「空闲」时显示的基础 tick 是默认 100**：进度条上限取 `ticksPerOperation()`，
   本周期已抽到配方时用该配方的 `time`、空闲（还没抽）时用 `BASE_TICKS`。默认数据两者都是 100，
   只有数据包把某条配方的 `time` 改成非 100 时，空闲那一瞬间会显示 100（下一次抽取后就对了）。
## 0.18.0（2026-12-10）三台陨石机器「社区规范」重构

> 用户报障（2026-12-10）：① 无法被管道抽入抽出；② SFM 无法识别 / 无法输入输出；
> ③ 与本模组机器交互偶发被踢出服务器（无崩溃日志）；④ 输入槽没有过滤；⑤ 要求按 AE2 机器规律重构。
> 范围：`CatalystRoomBlockEntity`（贫/富催生室）、`MeteorBreedingChamberBlockEntity`、`CentrifugalDegradationRoomBlockEntity`。
> **逆熵装配室 / 控制器 / 驱动器 / 终端本轮不动。**

### 18.1 ✅ 物品能力改成「输入段 + 输出段」（问题 1 / 2 的直接原因）

- **根因**：0.17.x 的 `MachineItemHandler` 只包住**输入槽**（催生室 1 格、繁育仓 3 格、离心室 1 格），
  16 / 1 / 14 个输出槽**从来没有出现在 `Capabilities.ItemHandler.BLOCK` 里** ——
  管道与 SFM 能"看到"机器却抽不到任何产物。
- **修法**：照 AdvancedAE 反应仓（`ReactionChamberEntity` / `AdvancedAE#initCapabilities`）的做法，
  不再手写 `IItemHandler`，改用 AE2 自己的库存组合件：

  ```
  CombinedInternalInventory(
      FilteredInternalInventory(输入切片, 只进不出 + 配方过滤),
      FilteredInternalInventory(输出切片, 只出不进 + 按面判定))
  → InternalInventory.toItemHandler()
  ```

  新增 `content/meteor/MeteorMachineExposure`（删掉 `MachineItemHandler`）。
  provider 也改成带面：`(be, side) -> be.getExposedItemHandler(side)`（`side` 可能是 null）。
- **踩到的坑（已修）**：AE2 的 `InternalInventory#getSubInventory(from,to)` 返回的 `SubInventoryProxy`
  **没有覆写 `getSlotLimit`**，会落到接口默认值 **99** → 对外能力的单槽上限会从 1024/64 悄悄变成 99。
  所以自己写了 `MeteorMachineExposure.Slice`（带下标平移的切片，`getSlotLimit`/`isItemValid` 一并转发）。

### 18.2 ✅ 配方驱动输入过滤（问题 4）

新增 `content/meteor/MeteorRecipeFilter`，数据全部来自 `RecipeManager`（经 `EntropyRecipeLookup` 缓存一 tick）：

| 机器 | 槽 | 判定 |
|---|---|---|
| 贫/富催生室 | 0 活性陨 | `living_yunkuang` 且该档位存在催化室配方 |
| 贫/富催生室 | 1 期望槽 | 必须是**本档位**某条配方的 `output`（贫陨池的矿不能塞进富陨期望槽） |
| 繁育仓 | 0/1 活性陨 | 某条繁育配方的 `catalyst` 命中（都没写 catalyst 时回退活性陨） |
| 繁育仓 | 2 陨石粉 | 某条繁育配方的 `input` 命中 |
| 离心室 | 0 输入 | 某条离心配方的 `input` 命中 |

- 液体同理（固定白名单）：`acceptsCatalystFluid` 只认 `Fluids.WATER` / `Fluids.LAVA`，
  通过 `GenericStackInv#isAllowedIn` 覆写实现 → 桶 / 流体管道 / ME 流体接口共用同一道闸门。
- **回退**：某类型配方被数据包删光时机器会回退 0.16.9 硬编码表继续工作，过滤同步回退
  （`CatalystOrePool` / `CentrifugalOreData.isConvertible` / `ae2:sky_dust`），避免「能干活但塞不进去」的死锁。

### 18.3 ✅ 交互与菜单防御（问题 3：只做到「加防御」，**根因未定位**）

- 三台方块 `useWithoutItem` 全部改走 `MachineInteraction.openMenuSafely(...)`：
  服务端执行 `MenuOpener.open` 整条链路（含菜单构造器与 `initMenu`），抛 `Exception` → 记 ERROR + 返回 `PASS`；
  客户端只回 `SUCCESS` 不执行动作（`MenuOpener` 在客户端会 `Preconditions` 抛异常）。
  桶交互也用 `MachineInteraction.guard(...)` 包住。
- 三个菜单的 `broadcastChanges` / `standardDetectAndSendChanges` 全部 `try/catch(Exception)` + 记 WARN
  （这两处每 tick 跑一次，是「静默掉线」最典型的抛出点）。
- 修掉两处**真实存在的服务端 NPE**（都会在 `IGridTickable#tickingRequest` 里抛，
  被 AE2 的 `TickHandler` 包成 `ReportedException` → **崩服**，不是静默踢人）：
  - `MeteorBreedingChamberBlockEntity`：`getMainNode().getGrid().getEnergyService()` 未判空；
  - `CatalystRoomBlockEntity`：同一处（原来只在 `needFromGrid > 0` 时才用到，但一旦用到就可能 null）。
- 所有新增能力回调遇空/未知状态返回安全值（`null` / `0` / `false`），不抛 NPE。

### 18.4 ✅ 自动化证据

`build/gametest_018b.log` 末两行原文：

```
[22:00:33] [Server thread/INFO] [minecraft/GameTestServer]: ========= 142 GAME TESTS COMPLETE IN 12.06 s ======================
[22:00:33] [Server thread/INFO] [minecraft/GameTestServer]: All 142 required tests passed :)
```

130 → 142（新增 12 条，**没有删改任何既有断言**；唯一被改的是 `CatalystRoomItemPushGameTest` 里
「对外只暴露 1 个槽」这句 —— 它描述的正是本轮被修的缺陷，现改为 `SLOTS` 并**加强**了反例）：

- `MeteorMachineCapabilityGameTest`（8 条）：每面能力非 null（含无方向查询）/ 催生室只收活性陨+本档位期望矿 /
  繁育仓只收活性陨+陨石粉 / 离心室只收陨铁 / 脏土一律被拒且槽位不变 / 输出可抽输入不可抽（三台一起）/
  输出可抽面跟随 `allowedOutputs` / 流体只收水与岩浆 / 存档往返（三台各验）物品还在。
- `MeteorMachineMenuSafetyGameTest`（4 条）：三台机器菜单服务端各构造一次 /
  `broadcastChanges` 连续 3 次不抛 / 对四方块各模拟一次右键不抛 / `openMenuSafely` 抛异常时返回 PASS。

### 18.5 ⚠️ 未验证 / 风险（一律当未完成看待）

1. **⚠️ 管道与 SFM 都没进游戏跑过**（本轮唯一必须人工补的一条）。
   GameTest 只能证明「`Capabilities.ItemHandler.BLOCK` 每面都有、插入/抽取按槽位与面生效」，
   **不能**证明 Mekanism 管道真的会来查、SFM 真的能识别这台方块（它们是客户端/脚本层的模组）。
   验收步骤：进 `Antr开发`（或 `AENX-0.4.2`）——
   a) 给贫陨催生室接 MEK 逻辑/机械管道，从输出面抽、往输入面灌活性陨；
   b) 写一条 SFM 程序 `INPUT` / `OUTPUT` 到该方块（`sfm:disk`），确认能识别且能读写；
   c) 在「输出方向」面板里关掉某一面，确认该面抽不出东西。
2. **⚠️ 问题 3「被踢出服务器」的根因没有定位**。没有现场 `logs/latest.log`，
   本轮只做到「加了防御 + 有测试兜住交互与菜单同步」。
   本轮**确实找到并修掉了两处服务端 NPE**（见 18.3 结尾），但它们会导致**崩服**而不是静默踢人，
   所以不能宣称就是这个报障的原因。下次复现请抓 `logs/latest.log`（关键字
   `Internal Exception` / `Failed to handle packet` / `Missing required widget`）与本轮新增的
   `entropy_tech` 前缀 ERROR 日志。
3. **⚠️ `side == null` 的能力查询语义取并集**：不带方向查询时输出槽<b>可抽</b>
   （三台机器的 `updateOutputSides` 会把空集收敛成全开）。若某个管道用无方向查询做"只读探测"，
   它看到的是「输入 + 输出」全部槽位，与 AE2 自己的 `AEBaseInvBlockEntity#getExposedItemHandler(null)`
   语义一致，但与本模组 0.17.x 的「只 1 格」不同 —— 装回旧版存档不需要迁移，物品不丢。
4. **⚠️ 单槽上限 1024（催生室）由 `Slice` 保住**：如果以后有人把 `Slice` 换回 AE2 的
   `getSubInventory(...)`，上限会静默变成 99（已由 `CatalystRoomItemPushGameTest` 守住，但仍记一笔）。
5. **⚠️ 液体白名单是"机器本体参数"而不是配方驱动**：催化室配方里没有流体字段，
   所以只按用户要求硬编码「水 / 岩浆」。若以后要让数据包换流体，需要给 `CatalystRoomRecipe` 加字段。
6. **⚠️ 旧存档里已经存在的非白名单流体不会被清掉**：`GenericStackInv#readFromChildTag` 不做白名单校验，
   只保证「新的注入」被拒（不改动旧数据，与 0.15.0 定下的 Q4=C 一致）。
7. **⚠️ 部署侧**：`D:\.minecraft\versions\AENX-0.4.2` 这个目录里**只有** `mmcr_structure_export`，
   既没有实例 `.jar/.json` 也没有 `mods`（本轮按指令新建了 `mods` 并投放 0.18.0）。
   当前真正在用的 AENX 实例是 `AENX-0.5.0` 与 `AENX-0.5.1pillow`，两者仍是 **0.17.2**（本轮未动，按要求只部署两个目录）。
