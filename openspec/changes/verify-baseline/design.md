## Context

交接文档记录了三次同类事故：脚本/配置漂移导致「改了没生效」（LESSONS §9）、只写常量不调用（§7）、
靠自述而非证据判断完成度。本轮的设计原则因此是：**让工具自己说真话**，而不是再加一层说明。

## Decisions

### D1 mixin 清单从 JSON 读，而不是继续维护两份
脚本里的 9 个名字里有 5 个在 `mixins.json` 中根本不存在。任何"手工同步清单"都会再次漂移，
所以脚本解析 `mixins.json`（`ConvertFrom-Json`），只保留一个真相源。

### D2 方向配置用位掩码存 NBT
`RelativeSide` 是 6 值枚举，用 `int` 掩码（`1 << ordinal`）比存字符串数组更短、更容易做缺省回退：
标签缺失 → 各机器原有默认（催化室/繁育仓全开、反应室全关）。键名统一为 `outputSides`，
编解码集中在 `content/OutputSides.java`，避免三份实现继续漂移。

### D3 测试断言走公开面（能力 / 公开方法）
A2 走 `Capabilities.ItemHandler.BLOCK`，A3 直接调用 `OutputPusher.push`，B1 走 `isPoweredNow()` + 方块状态。
直接读 `getInventory()` 的老写法在"能力没注册"的 bug 下依然会通过，不能作为证据。

### D4 通电测试用创造能量仓 + 反例
`AEBlocks.CREATIVE_ENERGY_CELL` 是仓库里既有的测试手段（`EntropyAssemblerNetworkGameTest` 同款）。
同时保留"孤立机器必须不亮"的反例，避免测试因为状态恒真而假绿。

### D5 清理保留证据
`build_*.txt` 移入 `build/logs/` 而不是删除；历史 jar 移入 `build/libs/archive/`。
清理只动构建产物，不动任何源码或资源。

## Risks

- GameTest 环境带 315 个 mod，启动 3–8 分钟；若 OOM 则把 `-Xmx3G` 提到 4G 重跑。
- B1 依赖网格成形与 tick，固定等待 120 tick；若在记录环境里抖动，改为轮询式断言（最多 200 tick）。