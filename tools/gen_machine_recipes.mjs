// ============================================================================
//  五台工作方块的「倍率产出」配方生成器
// ----------------------------------------------------------------------------
//  运行： node tools/gen_machine_recipes.mjs
//  输出： data/entropy_tech/recipe/machine/*.json
//
//  规则（与需求逐条对齐）：
//    输入不变（100mb 熔岩/水 + 1 陨石粉），5 台机器分别产出 4 / 16 / 64 / 256 / 1024。
//    只有**未压缩**的「陨矿杂质」「陨矿纯质」进这些机器；压缩系列不进。
//
//  ⚠ 倍率不是按列表顺序硬配的，而是按**每台机器实测能存住的数量**配的：
//    extendedae:crystal_assembler   → ×4
//    advanced_ae:reaction           → ×16
//    neoecoae:working_station       → ×64
//    data_energistics:reassembler   → ×256（拆成 3 堆：99+99+58，它最多 3 堆）
//
//  ae2lt:overload_processing 已按需求移除（它能存 1024，但需求最终不用它）。
//  各机器能承受的数量都是探针实测出来的（getResultItem 读回真实数量），不是猜的。
//
//  各机器的配方格式是拆 jar 读 codec 得到的，字段名互不相同，不能想当然：
//    extendedae:crystal_assembler      input_fluid{amount,ingredient{fluid}} / input_items[{ingredient}] / output{id,count}
//    advanced_ae:reaction              input_energy + input_fluid{amount,ingredient{fluid}} / input_items[{amount?,ingredient}] / output{"#":count,"#t":id}
//    neoecoae:integrated_working_station  energy + inputFluid{amount,tag} / inputItems[{count,item}] / itemOutput{count,id}
//    ae2lt:overload_processing         priority + inputs[{ingredient,count}] / inputFluid{id,amount} / results[{id,count}] + totalEnergy/lightningCost/lightningTier
//    data_energistics:data_integrated_charger  ← **没有流体字段**，见文件末尾注释，暂未生成
// ============================================================================
import fs from "node:fs";
import path from "node:path";
import url from "node:url";

const ROOT = path.resolve(path.dirname(url.fileURLToPath(import.meta.url)), "..");
const OUT = path.join(ROOT, "src/main/resources/data/entropy_tech/recipe/machine");

/**
 * 单个产出堆叠的上限（实测）：
 *   data_energistics:data_reassembler —— codec 限制 count ∈ [1;99]，
 *   写 256 会报 "Value must be within range [1;99]: 256"，必须拆成多堆。
 */
const STACK_CAP = {
  data_reassembler: 99,
};

/**
 * 把 n 个产物拆成若干个 ≤99 的堆叠。
 * 只有 output 是**列表**的机器能这么拆（data_reassembler 的 outputs.items、ae2lt 的 results）；
 * 单堆叠格式（crystal_assembler / reaction_chamber / working_station）的倍率必须 ≤99，
 * 好在它们分别是 ×4 / ×16 / ×64，天然够用。
 */
function splitStacks(item, n, cap) {
  const out = [];
  let left = n;
  while (left > 0) {
    const take = Math.min(cap, left);
    out.push({ id: "entropy_tech:" + item, count: take });
    left -= take;
  }
  return out;
}

const SUBJECTS = [
  { id: "yunkuang_zazhi", fluid: "minecraft:lava", label: "yunkuang_zazhi" },
  { id: "pure_yunkuang", fluid: "minecraft:water", label: "pure_yunkuang" },
];

// 每台机器：配方 id 后缀、倍率、以及各自的能量参数
// 能量/闪电数值需求里没给，这里按「倍率越高、代价越高」等比取值，方便你之后按体感调。
const MACHINES = [
  {
    key: "crystal_assembler",
    mult: 4,
    build: (item, fluid, n) => ({
      type: "extendedae:crystal_assembler",
      input_fluid: { amount: 100, ingredient: { fluid } },
      // amount 必须显式写：data_energistics 的「数据异步处理工场」会把这个配方导入成
      // 自己的通道配方，而它的导入器要求每个物品输入带 **正数 amount**
      // （否则日志里是 "Skipped external factory recipe ... because an item input has no positive amount"）。
      // 不写 amount 时晶体装配器本身照样能用，只是工场吃不到。
      input_items: [{ amount: 1, ingredient: { item: "ae2:sky_dust" } }],
      output: { count: n, id: "entropy_tech:" + item },
    }),
  },
  {
    key: "reaction_chamber",
    // 注：这台机器**能**在一次合成里存住 1024（getResultItem 读回 1024），
    // 但需求最终决定不用它承担 1024 这一档，恢复为 16。
    mult: 16,
    build: (item, fluid, n) => ({
      type: "advanced_ae:reaction",
      input_energy: 50000,
      input_fluid: { amount: 100, ingredient: { fluid } },
      // 同上：显式 amount 才能被「数据异步处理工场」导入
      input_items: [{ amount: 1, ingredient: { item: "ae2:sky_dust" } }],
      // advanced_ae:reaction 的 output 走 AE2 的 ItemStack codec，三个键各司其职：
      //   "#"  = 数量
      //   "#t" = **类型标记**（物品是 "ae2:i"，不是物品 id！写错会变成 ae2:missing_content）
      //   "id" = 真正的物品 id
      // 少写 "#" 会报 "No key #" 并**静默丢配方**；把物品 id 塞进 "#t" 则产出 ae2:missing_content。
      output: { "#": n, "#t": "ae2:i", id: "entropy_tech:" + item },
    }),
  },
  {
    key: "integrated_working_station",
    mult: 64,
    build: (item, fluid, n) => ({
      type: "neoecoae:integrated_working_station",
      energy: 200000,
      inputFluid: { amount: 100, tag: fluid },
      inputItems: [{ count: 1, item: "ae2:sky_dust" }],
      itemOutput: { count: n, id: "entropy_tech:" + item },
    }),
  },
  {
    key: "data_reassembler",
    mult: 256,
    build: (item, fluid, n) => ({
      // data_energistics 的 data_reassembler 支持流体：inputs.fluids。
      // （之前误用的是 data_integrated_charger，那个的 recipe 只有 inputs/result，没有流体字段。）
      type: "data_energistics:data_reassembler",
      inputs: {
        items: [{ item: "ae2:sky_dust", count: 1 }],
        fluids: [{ fluid, amount: 100 }],
      },
      // 1.21 的 ItemStack.CODEC 把 count 限制在 [1;99] —— 256 直接写会报
      // "Value must be within range [1;99]: 256" 并让整条配方消失。
      // outputs.items 是列表，所以拆成多个 ≤99 的堆叠求和。
      outputs: {
        items: splitStacks(item, n, STACK_CAP.data_reassembler),
      },
    }),
  },
];

fs.mkdirSync(OUT, { recursive: true });
let count = 0;
for (const subject of SUBJECTS) {
  for (const machine of MACHINES) {
    const file = subject.label + "_from_" + machine.key + ".json";
    const json = machine.build(subject.id, subject.fluid, machine.mult);
    fs.writeFileSync(path.join(OUT, file), JSON.stringify(json, null, 2) + "\n");
    count++;
  }
}
console.log("生成 " + count + " 条机器倍率配方 -> " + path.relative(ROOT, OUT));

// ---------------------------------------------------------------------------
//  关于 data_energistics
// ---------------------------------------------------------------------------
//  data_energistics 有两个长得像的方块，配方格式完全不同：
//
//    data_integrated_charger  ← recipe 类字段只有 inputs / result（无流体），已弃用
//    data_reassembler         ← inputs{items,fluids} / outputs{items}，**支持流体**，现采用
//
//  第 5 台（×256）用的是 data_reassembler。