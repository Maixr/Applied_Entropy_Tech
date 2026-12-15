## ADDED Requirements

### Requirement: 验证工装必须与配置一致
`verify_runtime.ps1` SHALL 从 `src/main/resources/entropy_tech.mixins.json` 读取期望的 mixin 列表，
不得硬编码；当 `-Version` 未提供时 SHALL 明确打印跳过版本断言，而不是静默通过。

#### Scenario: mixin 清单与配置同步
- **WHEN** 运行 `verify_runtime.ps1` 且 `mixins.json` 注册 5 个 mixin
- **THEN** 脚本只检查这 5 个，不产生任何 MISSING 行
- **AND** 新增 mixin 时不需要改脚本

#### Scenario: 日志路径失效时明确报错
- **WHEN** 默认日志路径不存在且未传 `-LogPath`
- **THEN** 脚本以退出码 2 结束并提示用 `-LogPath` 指定实例

### Requirement: TODO 中可自动验证的项必须有 GameTest
以下行为 SHALL 各有一条 GameTest 覆盖，且测试必须通过公开能力/公开方法断言，不得直接读内部库存冒充能力：
A2 物品能力推入、A3 输出方向弹出、A4 输出方向配置存档往返、B1 通电判定与方块状态、
C1 流体容量、C2 流体注入与抽出。每条测试 SHALL 带反例断言。

#### Scenario: 能力转发失效
- **WHEN** `EntropyTech.registerCapabilities` 漏注册 `Capabilities.ItemHandler.BLOCK`
- **THEN** `CatalystRoomItemPushGameTest.capabilityExposesInputSlot` 失败并指出能力未转发

#### Scenario: 方向配置不持久化
- **WHEN** 设置输出方向为仅 TOP 后存档、再读档
- **THEN** `DirectionalOutputSideGameTest` 读出仍是仅 TOP
- **AND** 修复前该测试失败（红），修复后通过（绿）

### Requirement: 交付物必须可复现
每轮交付 SHALL 递增 patch 版本，构建产物 SHALL 经 `gradlew.bat build --offline --no-daemon` 产生，
并 SHALL 只部署到 `Antr开发` 实例。

#### Scenario: 部署目标正确
- **WHEN** 完成构建
- **THEN** `Antr开发\mods` 内出现本轮的 `entropy_tech-0.15.0-*.jar`，且 `Antr021` 未被写入