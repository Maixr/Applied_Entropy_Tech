# AGENTS.md — AE2 熵变科技（entropy_tech）

> 任何 agent 进入本仓库先读这一页。细节不要抄进这里，去读 `docs/` 下的五份交接文档。

## 0. 一句话

Applied Energistics 2 的附属模组：NeoForge 1.21.1 / AE2 19.2.x / 依赖 AE2AddonLib、thunderbolt、Create（全部 compileOnly，绝不进产物）。

## 1. 开工流程（违反任何一条 = 返工）

1. **先 grill 再动手**：任何改动前跑一次 `grill-me`，把目标/边界/验证方式问清楚。用户明确要求过：**没得到回复就一直等**，不要自己猜着往下做。
2. **规格先行**：在 `openspec/changes/<id>/` 建一条 change（proposal → specs/design → tasks），AC 写进 specs 的 Requirement + Scenario。
3. **一次只做一个主题**：不夹带重构；`docs/PITFALLS.md` 的教训里，两次崩溃都源于「改了 A 忘了 B」。
4. **反馈回路先跑通**：先确认 build 与 GameTest 能跑，再写代码。没有红绿的改动不算完成。
5. **改完必须构建 + 部署 + 给验证步骤**；未进游戏验证的项在 `docs/TODO.md` 标 ⚠️，**不要把 ⚠️ 说成已修复**。
6. **每交付一轮 patch +1**（改 `gradle.properties` 的 `mod_version`），贴图/配方改动也算一轮。

## 2. 命令表（本机实测可用）

| 目的 | 命令 |
|---|---|
| 构建 | `gradlew.bat build --offline --no-daemon` |
| 游戏内自动化测试 | `gradlew.bat runGameTestServer --offline --no-daemon` |
| 运行时装载校验 | `powershell -NoProfile -ExecutionPolicy Bypass -File verify_runtime.ps1 -Version 0.15.0` |
| 部署（只到 Antr开发） | `Copy-Item build/libs/entropy_tech-<ver>-neoforge+mc1.21.1.jar 'D:\.minecraft\versions\Antr开发\mods\'` |

注意：`maven.neoforged.net` 本机不可达 → 一律 `--offline`；`compileJava UP-TO-DATE` 可能是假绿，必要时删 `build/classes/java/main`。

## 3. 十条铁律

全部在 `docs/PITFALLS.md`，改机器/AE2 集成前必须读：

§1 能力四件套手动注册 · §2 禁止手动重建 AE 节点 · §3 朝向策略不与自定义属性同名 · §4 界面控件三处一致（Java/样式 JSON/构造器）· §5 通电判定与灌缓存 · §6 流体槽三件套 · §7 `ticks` 是时间差 · §8 先翻 AE2AddonLib · §9 资源名字/256 画布 · §10 构建与部署

## 4. 文档地图

| 文件 | 什么时候读 |
|---|---|
| `docs/HANDOVER.md` | 第一次接手，一页速览 + 排障入口 |
| `docs/ARCHITECTURE.md` | 改任何类之前（包职责表 + 25 个关键类 + 三条数据流） |
| `docs/PITFALLS.md` | 写代码前必读（10 条铁律） |
| `docs/TODO.md` | 每轮收尾回填；⚠️ 一律当未完成看待 |
| `docs/LESSONS.md` | 踩坑史与根因，避免重复犯错 |

## 5. 目录约定

- `src/main/java/.../content/*` 按内容模块分包，`registry/` 是登记处，`EntropyTech.registerCapabilities` 是**能力注册的唯一入口**。
- `src/main/resources/` 资源；GUI/JEI 底图与动画帧**必须 256×256 画布**。
- `tools/` 下 115 个资源生成脚本**不参与构建**，只在需要重生成贴图/JSON 时手动跑。
- `run/gameTestServer/` 是 315 个 mod 的真实整合包实例，GameTest 就跑在它上面 —— 这是最可信的环境，但也最慢。

## 6. 通信约定

- 问题默认写在**正文**里（用户偏好，不要弹提问框）。例外：进入 plan 模式时用结构化提问，或需要多选/长选项时。
- 每轮报告格式：改了哪几处 + 依据（源码行 / 测试名 / 用户答复）+ 未验证项 ⚠️。
- UI 改动先给效果图再看代码。