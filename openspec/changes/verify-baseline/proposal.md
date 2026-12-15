## Why

0.14.9 的交接文档里，11 项状态是 ⚠️「代码已改但未进游戏验证」。这个状态不能支撑下一轮开发：
既不知道哪些真的成立，也不知道改动有没有打坏别的机器。本轮只接受**命令与日志能证明**的结论，
不接受自述；暴露出来的缺陷当场修掉，修不动的写回 TODO 并给失败证据。

## What Changes

- **验证工装**：`verify_runtime.ps1` 的 mixin 清单改为从 `entropy_tech.mixins.json` 读取（原来硬编码 9 个、
  实际注册 5 个，每次必报 5 个假 MISSING）；默认 `LogPath` 从旧实例 `new project` 改为 `Antr开发`。
- **自动化覆盖**：新增 6 个 GameTest，覆盖 TODO 里原先无法自动验证的 6 项——
  A2（ME 推入）、A3（输出弹出）、A4（方向配置）、B1（通电贴图）、C1（流体容量）、C2（流体注入/抽出）。
- **缺陷修复**：输出方向配置（`allowedOutputs`）从未写入 NBT，重进世界后回到默认；三台机器（繁育仓、
  两档催化室、反应室）统一用 6 位掩码持久化。
- **仓库清理**：根目录 292 个 `build_*.txt` + 1 个 `build_*.ps1` 移入 `build/logs/`；`build/libs` 只保留
  当前与上一版 jar；删除 `*.java.bak-*` 与未注册的 `SmartAnnihilationPlaneSkyDustMixin`。
- **交付**：`mod_version` → 0.15.0，构建产物部署到 `D:\.minecraft\versions\Antr开发\mods`（**不动 Antr021**）。

## Impact

- 代码：`CatalystRoomBlockEntity` / `MeteorBreedingChamberBlockEntity` / `EntropyAssemblerBlockEntity` 的
  save/load；新增 `content/OutputSides.java`；新增 6 个 `gametest/*.java`；重写 `verify_runtime.ps1`。
- 不影响：注册表、`neoforge.mods.toml` 依赖、mixin 清单、任何 `data/` 或贴图资源。
- 存档：只**新增**一个 NBT 键（缺失时回退各机器原有默认），旧存档行为不变；C1 的「旧存档超量数据保持不动」继续遵守。