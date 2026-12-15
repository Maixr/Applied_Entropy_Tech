# 铁律与坑（每条都对应一次崩溃或白改）

## §1 能力四件套：AE2 只给它自己的实体自动挂

AE2 的批量能力注册只遍历 `AEBlockEntities.BLOCK_ENTITY_TYPES»；经 AE2AddonLib 注册的实体一个都不在表里。**必须手动注册**：

| 能力 | 漏了的症状 | 注册写法 |
|---|---|---|
| `AECapabilities.IN_WORLD_GRID_NODE_HOST» | 每个方块各自成 1 节点孤立网络：线缆接不上、收不到电、ME 推不进、全部"未供能" | `event.registerBlockEntity(AECapabilities.IN_WORLD_GRID_NODE_HOST, type, (BE host, Void ctx) -> host)»，泛型形参必须显式命名，接口是 `appeng.api.networking.IInWorldGridNodeHost» |
| `Capabilities.ItemHandler.BLOCK» | ME 接口/物流管道**根本不吸附**，机器收不到物品 | 自实现 `IItemHandler»（含 `getSlotLimit»）逐台注册 |
| `Capabilities.EnergyStorage.BLOCK» | Mekanism 等送不进 FE | 自实现 `IEnergyStorage» |
| `Capabilities.FluidHandler.BLOCK» | 桶/流体管道灌不进 | `GenericStackFluidStorage(GenericStackInv)» |

## §2 节点生命周期：禁止手动 `destroy()» + `create()»

净 `ManagedGridNode» 一旦初始化就不允许再次 `create»，否则 `IllegalStateException: The node has already been initialized»。
「先放机器后接线缆不连」的正确修法是 §1 的宿主能力注册，**不是**在 tick / `neighborChanged» 里重建节点。
AE2 自己在 `onReady» 建、`setRemoved» 销毁，别插手。

## §3 朝向策略不能与自定义属性同名冲突

净 `OrientationStrategies.full()» 会加 6 向 `facing»；若方块自己又 `builder.add(HORIZONTAL_FACING)»（也叫 `facing»）→ 构造期崩。
正确：净 `getOrientationStrategy() = OrientationStrategies.horizontalFacing()»，并且**只** `builder.add(POWERED)»，不要再 add `FACING»，放置逻辑交给策略。

## §4 AE2 界面控件必须"三处一致"

新增控件时**同时**检查：
1. Java：净 `this.widgets.add("名字", widget)»；
2. 样式 JSON：净 `assets/ae2/screens/*.json» 的 `widgets» 里声明同名条目（否则 `Screen is missing required widget» 直接踢出世界）；
3. 构造器：控件字段真的被实例化（曾因漏实例化触发 NPE 崩溃）。
样式声明里的 `left/top» 只是占位，运行时可再 `setX/setY»。

## §5 通电判定与"灌缓存"

净 `isPoweredNow() = getAECurrentPower() > 1»。但 AE 网络供电时机器是**从电网直抽**的，内部缓存可能一直是 0 → 永远不亮。
解决：每 tick `fillInternalFromGrid()» 把网络电量灌进内部缓存：
净 `grid.getEnergyService().extractAEPower(space, Actionable.MODULATE, appeng.api.config.PowerMultiplier.ONE)»。
注意 `PowerMultiplier» 在 `appeng.api.config»，不是 `...networking.energy»。
状态刷新走 net `markForUpdate()» + 覆写 net `updateBlockStateFromBlockEntity»，净 IO 端口同款。

## §6 通用流体槽三件套

1. 存储用 net `GenericStackInv(Set.of(AEKeyType.fluids()), onChange, Mode.STORAGE, 1)»，**并且真的调用** `setCapacity(AEKeyType.fluids(), cap)»（只写常量不调用 = 容量无限，会出现 `64K / 1 B»）。
2. 对外能力用 `GenericStackFluidStorage(tank)»。
3. 显示用 AE2AddonLib 的 `FluidTankSlot»（照 AdvancedAE 反应仓）：净 `maxLevel» 是 **final**，必须在**构造屏幕前**就拿到容量 → 从菜单类型推档位容量，别读还没同步的 `@GuiSync» 值。
4. 同步链路：menu 实现 `IFluidTankHandler» 并在 `standardDetectAndSendChanges()» 发 `FluidTankStackUpdatePacket(idx, stack)»；screen 实现 `IFluidTankScreen» 的 `updateFluidTankContents»。

## §7 `IGridTickable» 的 `ticks» 是时间差

净 `tickingRequest(node, ticks)» 的 `ticks» 是"距上次调用经过的 tick 数"，所有累加都要净 `progress = Math.min(max, progress + ticks)»。
用 `progress++» + 无上限会在加速卡叠加时出现净 `(6/1)» 越界并卡死流程。
净 `SLEEP» 之后必须有人 `wakeDevice»，否则不再被调用。

## §8 先翻 AE2AddonLib，再自己写

GUI 控件/流体/同步/方向面板/工具栏按钮/注册层都有现成件（净 `FluidTankSlot»、净 `IFluidTankHandler» / `IFluidTankScreen»、净 `OutputDirectionMenu» / `IDirectionalOutputHost»、净 `ToolbarActionButton» / `AddonActionItems»）。
自写超过 30 行的控件/同步，几乎一定是在重复造轮子（本项目的流体槽曾因此三次返工）。

## §9 资源与渲染的名字/画布规则

- AE2 样式里的贴图路径**相对** `assets/ae2/textures/»（如净 `guis/xxx.png»）。
- GUI 底图、进度条精灵、JEI 底图**一律 256×256 画布**；否则被按 256 取样放大 1.4 倍。
- net `createDrawable(bg, x, y, w, h)» 也假设 256 画布。
- 动画贴图净 `frametime» 与帧数：净 `16×160» = 10 帧；净 `.mcmeta» 里净 `frametime: 4»。
- 机器六面贴图靠模型 `elements[0].faces» 映射；净 `_on» 模型的 east/west 曾因美术习惯反了，已交换。

## §10 构建与部署

- 净 `maven.neoforged.net» 在本机不可达 → 一律净 `--offline»，并净 `-Djava.net.preferIPv6Addresses=true»。
- `compileJava» 显示净 `UP-TO-DATE» 时可能是假绿；要删净 `build/classes/java/main» 或加净 `--no-build-cache»。
- 游戏运行时**绝不覆盖 mods 里的 jar**；覆盖后核对净 `logs/latest.log» 的会话启动时间。
- 部署目标只写存在的目录（净 `Antr开发» / `Antr021»）。
