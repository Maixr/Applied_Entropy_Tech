# AE2 熵变科技 — 交接总纲

> 给接手者的入口。配套四篇：ARCHITECTURE（架构）/ PITFALLS（铁律与坑）/ TODO（未验证与已知问题）/ LESSONS（踩坑史与根因）。
> 本文所有路径相对仓库根 `D:\mod creater\mods\entropy_tech»。

## 1. 一页速览

| 项 | 值 |
|---|---|
| modid / 名称 | `entropy_tech» / AE2 Entropy Tech |
| 当前版本 | **0.14.9**（规则：每交付一轮 patch +1，改 `gradle.properties» 的 `mod_version»） |
| MC / NeoForge | 1.21.1 / 21.1.248（构建用）· 运行时实例是 21.1.251（补丁级兼容） |
| AE2 | 19.2.x（运行时 19.2.19） |
| 必需前置 | Applied Energistics 2、**AE2AddonLib**（净 `net.pedroksl.ae2addonlib»） |
| 可选前置 | JEI（分类）、GuideME（指南书页面）、AdvancedAE（仅作代码参考） |
| 构建 | `gradlew.bat build --offline --no-daemon»，JDK 21 |
| 产物 | `build/libs/entropy_tech-<ver>-neoforge+mc1.21.1.jar» |
| 部署实例 | `D:\.minecraft\versions\Antr开发\mods»、`D:\.minecraft\versions\Antr021\mods» |

**部署前必查**：两个目录都要 `Test-Path» 为真；只往存在的目录放（历史上因实例改名，脚本静默跳过导致"改了但没生效"）。

## 2. 这个模组做了什么（能力盘点）

- **熵系统**：自定义 `AEKeyType»（净 `EntropyKeyType» / `EntropyKey» / `EntropyStorage»），反应室把物品熵化、熵缓存可被 ME 网络读写，附带存储元件与反合成表。
- **陨石线（当前重点）**：陨石繁育仓 → 贫陨/富陨催化室 → 28 种陨孕矿；活性陨为燃料，水为催化介质；输出自动弹出到相邻容器或 ME 网络。
- **机器与终端**：原始驱动器（按格子数分 4 种菜单）、原始终端（含关闭检测与不稳定状态）、控制器分级与频道扩展（含 mixin）。
- **装饰/世界**：陨石边框方块、发光方块、矿石与冶炼链。
- **集成**：JEI（繁育 + 两档催化三个分类）、GuideME（18 篇中英页面）、GameTest 26 个。

## 3. 接手第一步 checklist

1. 读 ARCHITECTURE 的"包职责表"和"关键类表"，不要瞎翻 119 个文件。
2. 读 PITFALLS 全文（10 条铁律，每条都对应一次崩溃或白改）。
3. 打开 TODO，把"未验证"当成"未完成"看待 —— 不要相信之前的自述。
4. 本地跑一次 `gradlew.bat build --offline --no-daemon»，确认 0 error 且 jar 时间戳更新。
5. 进游戏按 TODO 的验证步骤逐项确认；确认一项就把该行改成已验证并注明日期。

## 4. 排障入口

| 现象 | 先看 |
|---|---|
| 启动即崩 | `crash-reports/» 最新文件，看 `Description:» 与第一条 `at TRANSFORMER/entropy_tech» |
| 资源加载失败 / 界面打不开 | `logs/latest.log» 搜 `entropy_tech»，AE2 界面常见 `Screen is missing required widget» |
| 机器不连网 / 不受电 / 不吃物品 | 依次怀疑：能力未注册 → 见 PITFALLS §1 四件套；节点被手动重建 → 见 PITFALLS §2 |
| 贴图不切换 | PITFALLS §5 通电判定与灌电；确认 `front.png.mcmeta» 与 `_on/_off» 模型都在 |
| 液体显示异常 | PITFALLS §6 流体槽三件套（GenericStackInv + FluidTankSlot + 容量） |
| 进度条数字越界 | PITFALLS §7 `ticks» 语义与 clamp |

## 5. 交接约定（务必保持）

- **先读源码再写码**：AE2 / AE2AddonLib / AdvancedAE 的 jar 都在实例 `mods/» 里，用 vineflower 反编译后照抄，不要凭记忆写 API。
- **先翻 AE2AddonLib**：GUI 控件、流体槽、方向面板、工具栏按钮都有现成件（见 PITFALLS §8 与技能 `ae2-addonlib-first»）。
- **改完必须构建 + 部署 + 说明验证步骤**；未验证的改动在 TODO 里标 ⚠️，不要宣称"已修复"。
- **每轮只改一个主题**，避免"改 A 忘 B"（历史上连续两次因为漏配套崩溃）。
