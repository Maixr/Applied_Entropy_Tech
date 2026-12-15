# 配方编写指南（entropy_tech）

> 面向魔改：数据包覆盖、KubeJS 增删、以及每一条机器加工配方的字段含义。
> 本文所有 id 都对应 `src/main/resources/data/entropy_tech/recipe/<文件名>.json`。

## 0. 三条规则（先看这个）

1. **配方 id = 文件相对路径去掉 `.json`**，命名空间固定 `entropy_tech`。
   例：`data/entropy_tech/recipe/catalyst_room_rich_meteor_diamond.json` → `entropy_tech:catalyst_room_rich_meteor_diamond`。
2. 从 0.17.2 起，每个 JSON 里也**显式写了 `"id"` 字段**，与路径推导出的 id 完全一致。
   这个字段是给人/工具看的（JEI、KubeJS 脚本、编辑器），**加载器仍然按路径取 id**；
   所以覆盖配方时**路径必须一致**，只改内容。
3. 想改数值，不要改模组 jar：在你的数据包里放同路径同名的 JSON（内容整条替换）；
   想删掉，用 `KubeJS: ServerEvents.recipes(e => e.remove({ id: 'entropy_tech:xxx' }))`。

## 1. 三种机器加工配方

### 1.1 催化室 `entropy_tech:catalyst_room`

每条配方 = **某档位下的一个可能产出**（贫陨 15 条 / 富陨 14 条）。抽取是「按 `order` 升序逐条掷骰，先中者得」，
所以某矿的实际概率 = `chance × Π(前面每条都没中)`。

| 字段 | 类型 | 必填 | 默认 | 说明 |
|---|---|---|---|---|
| `id` | string | 建议 | — | 与路径一致的配方 id（工具用） |
| `tier` | `"poor"` / `"rich"` | 是 | — | 贫陨 / 富陨催化室 |
| `order` | int | 否 | 1000 | 抽取顺序，升序；同 order 按 id 排序 |
| `output` | 物品栈 | 是 | — | 产出，通常是 `entropy_tech:meteor_*` |
| `chance` | 0..1 | 否 | 0.15 | 基础概率 |
| `energy` | long | 否 | 档位值 | 每次操作 AE 能耗（贫 100 / 富 800） |
| `time` | int | 否 | 100 | 基础 tick（加速卡在此基础上对半，下限 5 tick） |
| `expected_bonus` | 0..1 | 否 | 0.02 | 期望槽每格加成（0.17.1 新增） |
| `max_chance` | 0..1 | 否 | 1.0 | 加成后的概率上限（0.17.1 新增） |

示例（富陨·钻石）：

```json
{
  "id": "entropy_tech:catalyst_room_rich_meteor_diamond",
  "type": "entropy_tech:catalyst_room",
  "tier": "rich",
  "order": 7,
  "output": { "id": "entropy_tech:meteor_diamond", "count": 1 },
  "chance": 0.15,
  "energy": 800,
  "time": 100,
  "expected_bonus": 0.02,
  "max_chance": 1
}
```

### 1.2 离心降解室 `entropy_tech:centrifugal_degradation`

每条配方 = 一种陨孕矿 → 一条候选产出链（按顺序取第一个存在的）+ 副产物概率。

| 字段 | 类型 | 说明 |
|---|---|---|
| `input` | 物品/标签 | 输入（通常是 `entropy_tech:meteor_*` 或标签） |
| `family` | string | 材质族（`iron/copper/precious/gem/...`），影响工具提示 |
| `outputs` | 列表 | 候选链，每项 `{ "item": ... }` 或 `{ "tag_id": ... }` + `count` |
| `chances` | 对象 | 副产物概率（`primary_extra` / `secondary` / `tertiary` 等，缺省用 `CentrifugalChances.DEFAULT`） |
| `energy` / `time` | long / int | 500 AE / 100 tick |

> ⚠️ 标签字段故意叫 **`tag_id`** 而不是 `tag`：本整合包的 Almost Unified 会递归改写
> 配方 JSON 里的 `{"tag": ...}`（实测把 `c:raw_materials/zinc` 改成 `create:raw_zinc`），
> 会破坏「取标签第一个物品」的旧语义。写成 `tag_id` 可以绕开它，运行时再解析标签。

示例（普通矿）：

```json
{
  "id": "entropy_tech:centrifugal_degradation_meteor_iron",
  "type": "entropy_tech:centrifugal_degradation",
  "input": { "item": "entropy_tech:meteor_iron" },
  "family": "iron",
  "outputs": [
    { "tag_id": "c:raw_materials/iron", "count": 3 },
    { "item": "minecraft:raw_iron", "count": 3 }
  ],
  "energy": 500,
  "time": 100
}
```

### 1.3 陨石繁育仓 `entropy_tech:meteor_breeding_chamber`

| 字段 | 类型 | 说明 |
|---|---|---|
| `input` | 物品 | 输入（`entropy_tech:living_yunkuang`） |
| `chance` | 对象 | 概率公式参数：`min_chance` / `linear_start` / `linear_end` / `max_chance` |
| `parallel` | 对象 | 并行公式参数 |
| `energy` / `time` | long / int | 100 AE / 100 tick |

示例见 `meteor_breeding_chamber_living_yunkuang.json`。

## 2. 全部机器配方 id（59 条）

### 催化室·贫陨（15）
```
entropy_tech:catalyst_room_poor_meteor_aluminum
entropy_tech:catalyst_room_poor_meteor_amethyst
entropy_tech:catalyst_room_poor_meteor_certus_quartz
entropy_tech:catalyst_room_poor_meteor_coal
entropy_tech:catalyst_room_poor_meteor_copper
entropy_tech:catalyst_room_poor_meteor_glowstone
entropy_tech:catalyst_room_poor_meteor_iron
entropy_tech:catalyst_room_poor_meteor_lapis_lazuli
entropy_tech:catalyst_room_poor_meteor_lead
entropy_tech:catalyst_room_poor_meteor_nickel
entropy_tech:catalyst_room_poor_meteor_quartz
entropy_tech:catalyst_room_poor_meteor_redstone
entropy_tech:catalyst_room_poor_meteor_silver
entropy_tech:catalyst_room_poor_meteor_tin
entropy_tech:catalyst_room_poor_meteor_zinc
```

### 催化室·富陨（14）
```
entropy_tech:catalyst_room_rich_meteor_diamond
entropy_tech:catalyst_room_rich_meteor_draconium
entropy_tech:catalyst_room_rich_meteor_dyedreamquartz
entropy_tech:catalyst_room_rich_meteor_emerald
entropy_tech:catalyst_room_rich_meteor_fluorite
entropy_tech:catalyst_room_rich_meteor_gold
entropy_tech:catalyst_room_rich_meteor_naquadah
entropy_tech:catalyst_room_rich_meteor_netherite
entropy_tech:catalyst_room_rich_meteor_osmium
entropy_tech:catalyst_room_rich_meteor_ruby
entropy_tech:catalyst_room_rich_meteor_titanium
entropy_tech:catalyst_room_rich_meteor_tungsten
entropy_tech:catalyst_room_rich_meteor_uranium
entropy_tech:catalyst_room_rich_meteor_windrunner_crystal
```

### 离心降解室（29）
```
entropy_tech:centrifugal_degradation_meteor_aluminum
entropy_tech:centrifugal_degradation_meteor_amethyst
entropy_tech:centrifugal_degradation_meteor_certus_quartz
entropy_tech:centrifugal_degradation_meteor_coal
entropy_tech:centrifugal_degradation_meteor_copper
entropy_tech:centrifugal_degradation_meteor_diamond
entropy_tech:centrifugal_degradation_meteor_draconium
entropy_tech:centrifugal_degradation_meteor_dyedreamquartz
entropy_tech:centrifugal_degradation_meteor_emerald
entropy_tech:centrifugal_degradation_meteor_fluorite
entropy_tech:centrifugal_degradation_meteor_glowstone
entropy_tech:centrifugal_degradation_meteor_gold
entropy_tech:centrifugal_degradation_meteor_iron
entropy_tech:centrifugal_degradation_meteor_lapis_lazuli
entropy_tech:centrifugal_degradation_meteor_lead
entropy_tech:centrifugal_degradation_meteor_naquadah
entropy_tech:centrifugal_degradation_meteor_netherite
entropy_tech:centrifugal_degradation_meteor_nickel
entropy_tech:centrifugal_degradation_meteor_osmium
entropy_tech:centrifugal_degradation_meteor_quartz
entropy_tech:centrifugal_degradation_meteor_redstone
entropy_tech:centrifugal_degradation_meteor_ruby
entropy_tech:centrifugal_degradation_meteor_silver
entropy_tech:centrifugal_degradation_meteor_tin
entropy_tech:centrifugal_degradation_meteor_titanium
entropy_tech:centrifugal_degradation_meteor_tungsten
entropy_tech:centrifugal_degradation_meteor_uranium
entropy_tech:centrifugal_degradation_meteor_windrunner_crystal
entropy_tech:centrifugal_degradation_meteor_zinc
```

### 陨石繁育仓（1）
```
entropy_tech:meteor_breeding_chamber_living_yunkuang
```

### 其它配方（合成/搅拌/粉碎等，126 条）
```
entropy_tech:centrifugal_degradation_room
entropy_tech:compressed_yunkuang_1x
entropy_tech:compressed_yunkuang_1x_split
entropy_tech:compressed_yunkuang_2x
entropy_tech:compressed_yunkuang_2x_split
entropy_tech:compressed_yunkuang_3x
entropy_tech:compressed_yunkuang_3x_split
entropy_tech:compressed_yunkuang_4x
entropy_tech:compressed_yunkuang_4x_split
entropy_tech:compressed_yunkuang_5x
entropy_tech:compressed_yunkuang_5x_split
entropy_tech:compressed_yunkuang_6x
entropy_tech:compressed_yunkuang_6x_split
entropy_tech:compressed_yunkuang_7x
entropy_tech:compressed_yunkuang_7x_split
entropy_tech:compressed_yunkuang_8x
entropy_tech:compressed_yunkuang_8x_split
entropy_tech:compressed_yunkuang_9x
entropy_tech:compressed_yunkuang_9x_split
entropy_tech:entropy_assembler
entropy_tech:entropy_assembler_ae2cs
entropy_tech:entropy_calc_tablet
entropy_tech:entropy_storage_cell_16k
entropy_tech:entropy_storage_cell_1k
entropy_tech:entropy_storage_cell_256k
entropy_tech:entropy_storage_cell_4k
entropy_tech:entropy_storage_cell_64k
entropy_tech:entropy_storage_component_1k
entropy_tech:entropy_storage_component_4k
entropy_tech:meteor_abacus
entropy_tech:meteor_aluminum_blasting
entropy_tech:meteor_aluminum_smelting
entropy_tech:meteor_amethyst_blasting
entropy_tech:meteor_amethyst_smelting
entropy_tech:meteor_breeding_chamber
entropy_tech:meteor_certus_quartz_blasting
entropy_tech:meteor_certus_quartz_smelting
entropy_tech:meteor_coal_blasting
entropy_tech:meteor_coal_smelting
entropy_tech:meteor_copper_blasting
entropy_tech:meteor_copper_smelting
entropy_tech:meteor_diamond_blasting
entropy_tech:meteor_diamond_smelting
entropy_tech:meteor_draconium_blasting
entropy_tech:meteor_draconium_smelting
entropy_tech:meteor_dyedreamquartz_blasting
entropy_tech:meteor_dyedreamquartz_smelting
entropy_tech:meteor_emerald_blasting
entropy_tech:meteor_emerald_smelting
entropy_tech:meteor_fluorite_blasting
entropy_tech:meteor_fluorite_smelting
entropy_tech:meteor_glowstone_blasting
entropy_tech:meteor_glowstone_smelting
entropy_tech:meteor_gold_blasting
entropy_tech:meteor_gold_smelting
entropy_tech:meteor_iron_blasting
entropy_tech:meteor_iron_smelting
entropy_tech:meteor_lapis_lazuli_blasting
entropy_tech:meteor_lapis_lazuli_smelting
entropy_tech:meteor_lead_blasting
entropy_tech:meteor_lead_smelting
entropy_tech:meteor_naquadah_blasting
entropy_tech:meteor_naquadah_smelting
entropy_tech:meteor_netherite_blasting
entropy_tech:meteor_netherite_smelting
entropy_tech:meteor_nickel_blasting
entropy_tech:meteor_nickel_smelting
entropy_tech:meteor_osmium_blasting
entropy_tech:meteor_osmium_smelting
entropy_tech:meteor_quartz_blasting
entropy_tech:meteor_quartz_smelting
entropy_tech:meteor_redstone_blasting
entropy_tech:meteor_redstone_smelting
entropy_tech:meteor_ruby_blasting
entropy_tech:meteor_ruby_smelting
entropy_tech:meteor_silver_blasting
entropy_tech:meteor_silver_smelting
entropy_tech:meteor_tin_blasting
entropy_tech:meteor_tin_smelting
entropy_tech:meteor_titanium_blasting
entropy_tech:meteor_titanium_smelting
entropy_tech:meteor_tungsten_blasting
entropy_tech:meteor_tungsten_smelting
entropy_tech:meteor_uranium_blasting
entropy_tech:meteor_uranium_smelting
entropy_tech:meteor_windrunner_crystal_blasting
entropy_tech:meteor_windrunner_crystal_smelting
entropy_tech:meteor_zinc_blasting
entropy_tech:meteor_zinc_smelting
entropy_tech:poor_meteor_catalyst_room
entropy_tech:primitive_controller
entropy_tech:primitive_drive
entropy_tech:primitive_generator
entropy_tech:primitive_generator_amethyst
entropy_tech:primitive_terminal
entropy_tech:primitive_terminal_flint_fallback
entropy_tech:pure_yunkuang_1x
entropy_tech:pure_yunkuang_1x_split
entropy_tech:pure_yunkuang_2x
entropy_tech:pure_yunkuang_2x_split
entropy_tech:pure_yunkuang_3x
entropy_tech:pure_yunkuang_3x_split
entropy_tech:pure_yunkuang_4x
entropy_tech:pure_yunkuang_4x_split
entropy_tech:pure_yunkuang_5x
entropy_tech:pure_yunkuang_5x_split
entropy_tech:pure_yunkuang_6x
entropy_tech:pure_yunkuang_6x_split
entropy_tech:pure_yunkuang_7x
entropy_tech:pure_yunkuang_7x_split
entropy_tech:pure_yunkuang_8x
entropy_tech:pure_yunkuang_8x_split
entropy_tech:pure_yunkuang_9x
entropy_tech:pure_yunkuang_9x_split
entropy_tech:pure_yunkuang_from_crystal_assembler
entropy_tech:pure_yunkuang_from_data_reassembler
entropy_tech:pure_yunkuang_from_integrated_working_station
entropy_tech:pure_yunkuang_from_mixing
entropy_tech:pure_yunkuang_from_reaction_chamber
entropy_tech:rich_meteor_catalyst_room
entropy_tech:yunkuang_zazhi_from_crystal_assembler
entropy_tech:yunkuang_zazhi_from_data_reassembler
entropy_tech:yunkuang_zazhi_from_integrated_working_station
entropy_tech:yunkuang_zazhi_from_mixing
entropy_tech:yunkuang_zazhi_from_reaction_chamber
entropy_tech:yunkuang_zazhi_from_shapeless
```
## 3. 增删改的三种写法

### 3.1 数据包覆盖（推荐给整合包）

1. 在整合包里建 `kubejs/data/entropy_tech/recipe/<同名文件>.json`；
2. 内容整条替换（`id` 写成同一个）；
3. `/reload` 或重进存档。

### 3.2 KubeJS 删除

```js
ServerEvents.recipes(event => {
  event.remove({ id: 'entropy_tech:catalyst_room_rich_meteor_diamond' })
})
```

### 3.3 KubeJS 新增（自定义一条催化室配方）

```js
ServerEvents.recipes(event => {
  event.custom({
    type: 'entropy_tech:catalyst_room',
    tier: 'rich',
    order: 50,
    output: { id: 'entropy_tech:meteor_diamond', count: 1 },
    chance: 0.5,
    energy: 800,
    time: 60,
    expected_bonus: 0.04,
    max_chance: 0.8
  }).id('entropy_tech:catalyst_room_rich_meteor_diamond_boost')
})
```

## 4. 回退行为（重要）

每台机器都保留 0.16.9 的硬编码表：**当 RecipeManager 里一条该类配方都没有时**，
机器自动走旧逻辑（`CatalystOrePool` / `CentrifugalOreData` / 旧繁育公式），不会停产。
所以：删单条配方 = 少一个可能产出；删光该类配方 = 回到旧行为。