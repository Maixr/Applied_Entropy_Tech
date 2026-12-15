# 踩坑史与根因（写给下一个 agent：这些弯路别再走）

按主题归并，每条都给"当时怎么错的 → 根因 → 现在怎么做"。

## 1. 靠猜 API / 靠 javap 反推签名

- 错法：在没有 1.21.1 客户端类可反编译时，凭记忆写 net `GuiGraphics.blit(...)» 的参数顺序 → 水面花屏/缺失。
- 根因：没有可靠签名就动手。
- 现在：jar 都在 net `mods/» 里，用 vineflower 反编译真实源码再抄；实在没有就去反编译**同类模组**（AdvancedAE 是 AE2AddonLib 的第一用户）。

## 2. 把"单点修复"当"通用修复"

- 错法：修好繁育仓的 FE 能力后直接宣布"FE 已恢复"，但催化室**从未注册** net `Capabilities.EnergyStorage.BLOCK» → 催化室照旧不收电。
- 根因：改前没有列出"所有需要该能力的机器"清单。
- 现在：凡能力注册，先列机器清单，改完核对注册条数 == 机器数（本项目现在应为 5 台）。

## 3. 在 tick 里手动重建 AE 节点

- 错法：为修"先放机器后接线缆不连"，在 net `neighborChanged» 和 tick 里 net `getMainNode().destroy(); create(...)»。
- 后果：net `IllegalStateException: The node has already been initialized»，启动/开机即崩；而且把本来正常的连接反复拆掉。
- 根因：AE2 的节点一旦初始化不可重建；真正病因是能力未注册（见 PITFALLS §1）。
- 现在：绝不手动重建节点；连接问题先查宿主能力。

## 4. 朝向策略与自定义属性同名

- 错法：用 net `OrientationStrategies.full()» 同时自己 net `builder.add(HORIZONTAL_FACING)»。
- 后果：两个同名 net `facing» 属性，方块构造期抛 net `Trying to access unbound value» → 整个 RegisterEvent 失败 → "资源重载失败"。
- 现在：用 net `horizontalFacing()»，且不再手动 add net `FACING»。

## 5. AE2 控件"三处不一致"

- 错法一：加了 net `widgets.add("fluidTank", slot)»，但样式 JSON 没声明 → net `Screen is missing required widget: fluidTank» 踢出世界。
- 错法二：net `render()» 里已用 net `tankSlot»，但构造器未实例化 → net `NullPointerException ... setWidth» 崩。
- 现在：新增控件固定检查三处（Java 字段与构造、net `widgets.add»、样式 JSON），并在报告里逐条列出这三处。

## 6. 流体槽三次返工

1. 自己写蓝色 net `g.fill» → 显示自然度差、且不是"对应流体"。
2. 手写 net `blit» 铺原版水贴图 → 花屏。
3. 用 net `FluidBlitter» → 位置/裁剪仍不对。
4. 最终：AE2AddonLib 的 net `FluidTankSlot» + net `GenericStackInv»（照 AdvancedAE 反应仓），并补齐 net `setCapacity»。
- 根因：一开始没有"先翻 lib"的习惯。
- 现在：见 PITFALLS §8，以及技能 net `ae2-addonlib-first»。

## 7. 只写常量不调用

- 错法：net `FLUID_CAPACITY = 10000» 写了却从不 net `setCapacity(...)» → 槽容量无限，出现 net `64K / 1 B»。
- 现在：容量类改动必须验证"上限真的生效"（灌满后继续灌不增长）。

## 8. `ticks» 语义与越界

- 错法：净 `progress++» 而不是按 net `tickingRequest(node, ticks)» 的 net `ticks» 累加；且不 clamp。
- 后果：加速卡叠加后进度显示 net `(6/1)» 并卡死。
- 现在：net `progress = Math.min(max, progress + ticks)»；状态机改动后必须用"多张加速卡"验证。

## 9. 部署到不存在的实例

- 错法：实例改名（net `Antr-0.2.2» → net `Antr开发» / net `Antr021»）后，部署脚本 net `Test-Path» 静默跳过 → 连续 3 轮"改了没生效"。
- 现在：部署脚本必须打印每个目标目录的 deployed/skipped，并用 jar 时间戳核对。

## 10. 交付节奏

- 用户明确要求：每轮 patch +1；问题在正文里问（不要用提问弹窗）；UI 改动先给效果图。
- 每轮报告要写清"改了哪几处 + 依据（源码哪一行 / 用户哪条答复）"，未验证项标 ⚠️。
