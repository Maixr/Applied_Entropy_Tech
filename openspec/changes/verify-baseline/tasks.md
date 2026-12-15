## 1. 固化
- [x] 1.1 新建 `AGENTS.md`（grill-first 流程、命令表、铁律索引、文档地图、通信约定）
- [x] 1.2 `openspec init --tools dsh`（`openspec/` + `.agents/skills/`）
- [x] 1.3 建立本 change

## 2. 验证工装
- [x] 2.1 `verify_runtime.ps1` 改为从 `mixins.json` 读清单
- [x] 2.2 默认 `LogPath` → `Antr开发`；无 `-Version` 时打印 SKIPPED

## 3. GameTest
- [x] 3.1 `CatalystRoomCapacityGameTest`（C1）
- [x] 3.2 `CatalystRoomItemPushGameTest`（A2）
- [x] 3.3 `OutputPushGameTest`（A3）
- [x] 3.4 `CatalystRoomPoweredGameTest`（B1）
- [x] 3.5 `FluidBucketInteractGameTest`（C2）
- [x] 3.6 `DirectionalOutputSideGameTest`（A4，预期先红）
- [x] 3.7 跑一次 `runGameTestServer` 记录基线红绿（run1: 4 红 → run2: 2 红 → run3: **96/96 绿**）

## 4. 修复
- [x] 4.1 输出方向持久化（`content/OutputSides.java` + 三台机器 save/load）
- [x] 4.2 修复 3.7 暴露的其它缺陷（F1 方向持久化 / F2 通电首刷 / F3 贴图染色 / F4 测试重复计数）

## 5. 清理与交付
- [x] 5.1 根目录 `build_*.txt` / `build_*.ps1` → `build/logs/`
- [x] 5.2 `build/libs` 只留 0.14.9 与 0.15.0（293 个历史 jar → `build/libs/archive/`）
- [x] 5.3 删除 2 个 `*.java.bak-*`；`SmartAnnihilationPlaneSkyDustMixin` **经核实已注册**在 `entropy_tech_extendedae.mixins.json`，保留（原计划里的"死代码"判断是错的）
- [x] 5.4 `mod_version` → 0.15.0，构建（897,843 B）
- [x] 5.5 部署到 `Antr开发`（大小校验一致；`Antr021` 确认未写入）
- [x] 5.6 回填 `docs/TODO.md`；人工验收见 `docs/MANUAL-CHECK-0.15.0.md`