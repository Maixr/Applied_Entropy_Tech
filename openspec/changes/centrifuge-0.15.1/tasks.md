## 1. 修复
- [x] 1.1 繁育仓 0..2 槽改为只进不出（ItemHandler + ME 存储）
- [x] 1.2 催化室输入槽同类修复
- [x] 1.3 `ReactantSlotExtractionGameTest`（2 条）

## 2. 离心降解室
- [x] 2.1 `CentrifugalOreData`（转化表 + 6 个材质族 + 有锭=金属）
- [x] 2.2 `CentrifugalDegradationRoomBlockEntity`（槽位/PH/FE-AE/产出/推送/存档）
- [x] 2.3 `CentrifugalDegradationRoomBlock`（POWERED + 朝向策略）
- [x] 2.4 `CentrifugalDegradationRoomMenu`（1+14 槽 + 5 卡槽 + GuiSync）
- [x] 2.5 `CentrifugalDegradationRoomScreen`（双进度条 + PH 指针 + 悬浮提示）
- [x] 2.6 样式 JSON + GUI 图改名 + GuideME 中英各一篇
- [x] 2.7 注册接线（方块/BE/菜单/界面/能力/升级卡）

## 3. 验证与交付
- [x] 3.1 `runGameTestServer` 全绿（0.15.1）：101 tests / 0 failed
- [x] 3.2 构建 0.15.1 jar（929,475 B）
- [x] 3.3 部署到 `Antr开发`（大小校验一致；`Antr021` 未写入）
- [x] 3.4 回填 `docs/TODO.md`（H 节）+ `docs/MANUAL-CHECK-0.15.1.md`