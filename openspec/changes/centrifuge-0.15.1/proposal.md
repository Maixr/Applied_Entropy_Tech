## Why

两件事挤在同一轮：

1. **繁育仓泄漏反应物**：`MeteorBreedingChamberBlockEntity` 把 0..2 号槽（活性陨×2 + 陨石粉）以
   `canExtract=true` 暴露给 `Capabilities.ItemHandler.BLOCK` 与 ME 存储，自动化会把反应物当产物搬空。
   催化室的输入槽（槽 0）有同一处缺陷。
2. **离心降解室只有占位逻辑**（缓存 + 贴图切换），本轮按用户给的规格把它做成真机器：
   陨孕矿 → 粗矿、PH 平衡机制、14 输出槽、5 卡槽、侧边自动弹出、GuideME 页面。

## What Changes

- 反应物槽统一改为「只进不出」：繁育仓 0..2、催化室 0、离心室 0；输入能力与网络存储都不允许抽取。
- 新增 `CentrifugalDegradationRoomBlockEntity`（约 560 行）替换 `SimplePoweredMachineBlockEntity` 占位：
  - 槽位 0 输入、1..14 输出；5 个升级卡槽；输入槽只进不出，输出槽只出不进。
  - 每次 1000 FE（= 500 AE，原版 1 AE = 2 FE），内部缓存 200,000 FE。
  - PH：`ph = 7 + lg(k)`，k 初值 1、范围 [1e-7, 1e7]；金属 k/=10、非金属 k*=10。
  - 速度：基础 100 tick；金属 `1.5^(ph-7)`、非金属 `1.5^(7-ph)`，tick 夹在 [1, 1200]；加速卡再减半。
  - 产出：3 个主产物；50% +3、25% +3、10% +5；30% 同色系 +3、15% 再 +3；12.5% +1 陨石粉。
- 转化表 `CentrifugalOreData`：`c:raw_materials/<key>` → `minecraft:raw_<key>` → `c:storage_blocks/<key>` →
  `minecraft:<key>_block`；都不命中则不转化（机器待机、不消耗）。金属 = 有锭。
- GUI：`centrifugal_degradation_room.png`（原 `entropy_assembler_art - 副本.png` 改名）+ 新样式 JSON +
  左右双向进度条（左条右→左、右条左→右，精灵 (193,0)/(224,0)）+ PH 指针（(208,80)，沿 y=91 平移）。
- 新菜单/界面/GuideME 中英各一篇；5 张卡（加速/能源各 5、红石 1）。

## Impact

- 代码：新增 6 个类（BE/Block/Menu/Screen/OreData/GameTest），改 5 处注册与 3 处能力暴露。
- 存档：离心室从占位 BE 换成新 BE —— **旧存档里的离心室会丢内容**（占位版本来就没有槽位，只有缓存），
  方块本身不变（同一 block id），不会变成空气。
- 资源：新增 1 张 GUI 图（改名自副本）、1 个样式 JSON、2 篇指南；不动任何既有贴图。