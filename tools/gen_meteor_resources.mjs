
// ============================================================================
//  陨矿家族资源生成器：物品模型 / 语言文件 / 配方
//  运行： node tools/gen_meteor_resources.mjs
//  幂等：语言文件是「读进来 → 合并 → 排序 → 写回」，重复运行不会丢别的键。
// ============================================================================
import fs from "node:fs";
import path from "node:path";
import url from "node:url";

const ROOT = path.resolve(path.dirname(url.fileURLToPath(import.meta.url)), "..");
const RES = path.join(ROOT, "src/main/resources");
const ITEM_MODELS = path.join(RES, "assets/entropy_tech/models/item");
const LANG = path.join(RES, "assets/entropy_tech/lang");
const RECIPES = path.join(RES, "data/entropy_tech/recipe");

export const FAMILY = [
  ["yunkuang_zazhi", "Meteorite Impurity", "陨矿杂质"],
  // 中文名必须带「杂质」，否则「压缩陨矿 ×3」和「压缩陨矿纯质 ×3」在物品栏里一眼分不出来
  ...[1,2,3,4,5,6,7,8,9].map((n) => ["compressed_yunkuang_" + n + "x", "Compressed Meteorite Impurity \u00d7" + n, "压缩陨矿杂质 \u00d7" + n]),
  ["pure_yunkuang", "Pure Meteorite", "陨矿纯质"],
  ...[1,2,3,4,5,6,7,8,9].map((n) => ["pure_yunkuang_" + n + "x", "Compressed Pure Meteorite \u00d7" + n, "压缩陨矿纯质 \u00d7" + n]),
  ["dyedream_yunkuang", "Dyedream Meteorite", "染梦陨"],
  ["chrono_yunkuang", "Chrono Meteorite", "春秋陨"],
  ["negentropy_yunkuang", "Negentropic Meteorite", "逆熵陨"],
  ["overload_yunkuang", "Overloaded Meteorite", "过载陨"],
  ["living_yunkuang", "Living Meteorite", "活性陨"],
  ["collapse_yunkuang", "Collapsed Meteorite", "坍缩陨"],
  ["primordial_yunkuang", "Primordial Meteorite", "鸿蒙陨"],
  ["finale_yunkuang", "Finale Meteorite", "终焉陨"],
];

const w = (p, obj) => { fs.mkdirSync(path.dirname(p), { recursive: true }); fs.writeFileSync(p, JSON.stringify(obj, null, 2) + "\n"); };
const cooked = (id, count) => { const o = { id }; if (count && count > 1) o.count = count; return o; };

// ---------------------------------------------------------------- 1. 物品模型
let models = 0;
for (const [id] of FAMILY) {
  w(path.join(ITEM_MODELS, id + ".json"), { parent: "minecraft:item/generated", textures: { layer0: "entropy_tech:item/" + id } });
  models++;
}

// ---------------------------------------------------------------- 2. 语言文件
for (const [file, idx] of [["zh_cn.json", 2], ["en_us.json", 1]]) {
  const p = path.join(LANG, file);
  const data = JSON.parse(fs.readFileSync(p, "utf8"));
  for (const row of FAMILY) data["item.entropy_tech." + row[0]] = row[idx];
  const sorted = {};
  for (const k of Object.keys(data).sort()) sorted[k] = data[k];
  fs.writeFileSync(p, JSON.stringify(sorted, null, 2) + "\n");
}

// ---------------------------------------------------------------- 3. 配方
// 3.1 陨矿杂质本体（原 KubeJS yunkuang.js 逐条等价搬运）
w(path.join(RECIPES, "yunkuang_zazhi_from_mixing.json"), {
  type: "create:mixing",
  ingredients: [
    { type: "neoforge:single", amount: 100, fluid: "minecraft:lava" },
    { item: "ae2:sky_dust" },
  ],
  results: [cooked("entropy_tech:yunkuang_zazhi")],
});
w(path.join(RECIPES, "yunkuang_zazhi_from_shapeless.json"), {
  type: "minecraft:crafting_shapeless",
  category: "misc",
  group: "entropy_tech",
  ingredients: [{ item: "ae2:sky_dust" }, { item: "minecraft:magma_block" }],
  result: cooked("entropy_tech:yunkuang_zazhi"),
});
// 粉碎：7 槽、每槽独立 10%（create:crushing，不是 pressing —— pressing 只有 2 个输出槽）
const t1 = [
  [3, "minecraft:raw_iron"], [3, "minecraft:raw_copper"], [3, "minecraft:raw_gold"],
  [3, "minecraft:quartz"], [3, "create:raw_zinc"], [3, "ae2:certus_quartz_crystal"],
  [3, "minecraft:redstone"],
];
const t2 = [
  [2, "minecraft:emerald"], [3, "minecraft:diamond"], [3, "mekanism:raw_uranium"],
  [3, "mekanism:raw_osmium"], [3, "mekanismsun:raw_silver"], [8, "neoecoae:raw_aluminum_ore"],
  [1, "minecraft:netherite_scrap"],
];
const crushing = (id, input, table) => w(path.join(RECIPES, id + ".json"), {
  type: "create:crushing",
  ingredients: [{ item: input }],
  processing_time: 100,
  results: table.map(([count, out]) => ({ chance: 0.1, count, id: out })),
});
// 粉碎（出矿）已按需求搬回 KubeJS：kubejs/server_scripts/yunkuang.js
// 在整合包里改产出/概率不需要重编模组；这里再生成会和 KubeJS 的配方重复。

// 3.15 陨矿纯质本体：Create 搅拌，1 陨石粉 + 100mb 水 -> 1 纯质
//      和「陨矿杂质」的搅拌配方（熔岩 + 陨石粉）互为对照：一个是熔岩烧结，一个是水洗提纯。
w(path.join(RECIPES, "pure_yunkuang_from_mixing.json"), {
  type: "create:mixing",
  ingredients: [
    { item: "ae2:sky_dust" },
    { type: "neoforge:single", amount: 100, fluid: "minecraft:water" },
  ],
  results: [cooked("entropy_tech:pure_yunkuang")],
});

// 3.2 压缩链：工作台 9 合 1
const nine = (outId, inId) => w(path.join(RECIPES, outId + ".json"), {
  type: "minecraft:crafting_shaped",
  category: "misc",
  group: "entropy_tech",
  key: { A: { item: inId } },
  pattern: ["AAA", "AAA", "AAA"],
  result: cooked("entropy_tech:" + outId),
});
for (let n = 1; n <= 9; n++) {
  nine("compressed_yunkuang_" + n + "x", n === 1 ? "entropy_tech:yunkuang_zazhi" : "entropy_tech:compressed_yunkuang_" + (n - 1) + "x");
}
for (let n = 1; n <= 9; n++) {
  nine("pure_yunkuang_" + n + "x", n === 1 ? "entropy_tech:pure_yunkuang" : "entropy_tech:pure_yunkuang_" + (n - 1) + "x");
}

// 3.3 可逆：1 个压缩件拆回 9 个下一级
// 用户明确要求压缩链可逆（9 合 1 之外还要有 1 拆 9）。
// 拆解用无序合成、单输入，产物 9 个 —— 和「9 合 1」构成互逆，不会白嫖数量。
const split = (id, inId, outId) => w(path.join(RECIPES, id + ".json"), {
  type: "minecraft:crafting_shapeless",
  category: "misc",
  group: "entropy_tech",
  ingredients: [{ item: "entropy_tech:" + inId }],
  result: { count: 9, id: "entropy_tech:" + outId },
});
for (let n = 1; n <= 9; n++) {
  const out = n === 1 ? "yunkuang_zazhi" : "compressed_yunkuang_" + (n - 1) + "x";
  split("compressed_yunkuang_" + n + "x_split", "compressed_yunkuang_" + n + "x", out);
}
for (let n = 1; n <= 9; n++) {
  const out = n === 1 ? "pure_yunkuang" : "pure_yunkuang_" + (n - 1) + "x";
  split("pure_yunkuang_" + n + "x_split", "pure_yunkuang_" + n + "x", out);
}

console.log("物品模型 " + models + " 个，配方 4 + 18 合 1 + 18 拆解 = 40 条，语言键 " + FAMILY.length * 2 + " 条");