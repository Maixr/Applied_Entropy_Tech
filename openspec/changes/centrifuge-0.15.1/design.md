## Decisions

### D1 反应物槽统一「只进不出」
改的是「能力暴露」而不是「逻辑判断」：让管道/网络根本抽不到，而不是在 tick 里判断谁抽的。
三台机器（繁育仓、催化的输入、离心室）一次改齐 —— `LESSONS §2` 的教训是只修单点会漏。

### D2 1 AE = 2 FE
用户指定按原版换算。机器内部仍用 AE 记账（与 AE2 的 `setInternalCurrentPower` 一致），
FE 能力在边界上乘/除 2；`FE_PER_OPERATION = 1000` 对应 `AE_PER_OPERATION = 500`。

### D3 PH 用 k 的乘除，而不是加减
`ph = 7 + lg(k)` 要求每档变化是 10 倍，因此金属 `k/=10`、非金属 `k*=10`，k 夹在 [1e-7, 1e7]
保证 ph ∈ [0, 14] 且 `lg` 永远有定义。用 k 的乘除天然避免下限 0 的奇点。

### D4 转化表按标签优先
先 `c:raw_materials/<key>`（整合包里 Mekanism 系等模组的粗矿都在这），再 `minecraft:raw_<key>`，
最后回退块 `c:storage_blocks/<key>` → `minecraft:<key>_block`。全不命中就不转化，避免把煤变成铁。

### D5 槽位坐标逐像素量自美术
不靠目测：用 PNG 解码 + 连通域找 16×15 的槽位填充块，得到 1 个输入 + 14 个环形输出，
菜单里直接写这些坐标（输入 79,40；环形见 Menu 常量）。

### D6 进度条自己画，不用 AE2 ProgressBar
AE2 的 ProgressBar 只支持单向填充（横向左→右、纵向下→上），而规格要求左右两条方向相反，
所以在 Screen.render 里用 `blit` 的 UV 偏移实现「从右往左」。

## Risks

- GUI 无法在 GameTest 里验证（无客户端）：像素与槽位对齐标 ⚠️，等人工看一次。
- 玩家存档里已有的占位离心室会被新 BE 顶替（槽位从无到有），行为变化在发布说明里写明。