## ADDED Requirements

### Requirement: 反应物槽只进不出
所有机器的反应物/输入槽 SHALL 只暴露插入能力，不得被 {@code Capabilities.ItemHandler.BLOCK} 或 ME 存储抽取。

#### Scenario: 繁育仓反应物槽
- **WHEN** 繁育仓 0..2 号槽里有活性陨与陨石粉
- **THEN** `extractItem` 对所有暴露槽位返回空，数量不变

#### Scenario: 催化室输入槽
- **WHEN** 富裕催化室槽 0 有活性陨
- **THEN** `extractItem(0, 1, false)` 返回空

### Requirement: 离心降解室产线
离心降解室 SHALL 把输入槽的 `entropy_tech:meteor_<key>` 转化为对应 `raw_*`（找不到时按块回退），
每次消耗 1 个输入与 1000 FE，并在输出槽产出 3..17 个粗矿（可另加陨石粉）。

#### Scenario: 陨铁转化
- **WHEN** 输入槽放 3 个 `meteor_iron`，机器接在有电网络上
- **THEN** 一次操作后输入剩 2 个，输出槽出现 3..17 个 `minecraft:raw_iron`

#### Scenario: 非法输入
- **WHEN** 输入槽放 8 个石头
- **THEN** 200 tick 内不消耗、不产出、PH 不变

### Requirement: PH 平衡机制
PH SHALL 为 `7 + lg(k)`，k ∈ [1e-7, 1e7] 初值 1；每处理一个金属 k/=10、非金属 k*=10；
PH 对处理时间的影响 SHALL 为金属 `1.5^(ph-7)`、非金属 `1.5^(7-ph)`，tick 夹在 [1, 1200]。

#### Scenario: 金属降低 PH
- **WHEN** 处理一个陨铁（金属）
- **THEN** `getPhExact()` 比处理前更小

#### Scenario: 非金属抬高 PH
- **WHEN** 处理一个陨煤（无锭 → 非金属）
- **THEN** `getPhExact()` 比处理前更大

### Requirement: GUI 几何与美术一致
界面 SHALL 使用 `centrifugal_degradation_room.png` 作为背景，左右进度条与 PH 指针按图上的像素坐标绘制，
槽位 SHALL 与图上 1+14 个格一一对应。

#### Scenario: 进度条方向
- **WHEN** 进度从 0 到满
- **THEN** 左条从右往左覆盖、右条从左往右覆盖