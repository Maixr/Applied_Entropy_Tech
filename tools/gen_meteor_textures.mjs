// ============================================================================
//  陨矿家族贴图生成器  (entropy_tech)  ——  AE2 美术风格版
// ----------------------------------------------------------------------------
//  运行： node tools/gen_meteor_textures.mjs
//  输入： tools/base_yunkuang_zazhi.png （原陨矿杂质 16x16 原图）
//  输出： assets/entropy_tech/textures/item/*.png (+ .mcmeta)
//
//  ── 为什么长这样 ──────────────────────────────────────────────────────
//  1) 色阶直接抄 AE2：本文件里的 ROCK / STEEL 数组是**从 appliedenergistics2-19.2.18.jar
//     里 sky_dust.png 与 cell_component_*.png 的实际像素统计出来的**，不是我自己配的色。
//     （原陨矿杂质用的就是 sky_dust 的那套灰绿，所以整族必须沿着它走。）
//  2) AE2 的画法是「量化色阶 + 1px 暗描边 + 左上受光的高光边 + 极少量高饱和点缀」，
//     不是渐变。所以这里对每张图做三件事：
//         quantize —— 把连续亮度压到 8~10 档色阶（去掉平滑渐变）
//         edge     —— 右下侧邻接透明的像素压成最暗一档（描边）
//         rim      —— 左上侧邻接透明的像素提到最亮一档（受光边）
//  3) 压缩等级不再靠右下角数字。AE2 的 cell_component_1k/4k/16k/64k/256k 是靠**内部纹样**
//     区分等级的；这里同样用「同心压缩环」表达，数字只作为右上角的小角标
//     （右下角是原版堆叠数的位置，绝不能放）。
// ============================================================================
import zlib from "node:zlib";
import fs from "node:fs";
import path from "node:path";
import url from "node:url";

const ROOT = path.resolve(path.dirname(url.fileURLToPath(import.meta.url)), "..");
const OUT_DIR = path.join(ROOT, "src/main/resources/assets/entropy_tech/textures/item");
const BASE_PNG = path.join(ROOT, "tools/base_yunkuang_zazhi.png");
const T = 16;
const FRAME_BYTES = T * T * 4;

// ---------------------------------------------------------------- PNG 读写
function decodePng(buf) {
  let off = 8, w = 0, h = 0, bitDepth = 8, colorType = 6;
  let palette = null, transparency = null;
  const idat = [];
  while (off < buf.length) {
    const len = buf.readUInt32BE(off);
    const type = buf.toString("ascii", off + 4, off + 8);
    const data = buf.subarray(off + 8, off + 8 + len);
    if (type === "IHDR") { w = data.readUInt32BE(0); h = data.readUInt32BE(4); bitDepth = data[8]; colorType = data[9]; }
    else if (type === "IDAT") idat.push(Buffer.from(data));
    else if (type === "IEND") break;
    off += 12 + len;
  }
  if (bitDepth !== 8 || (colorType !== 6 && colorType !== 3)) throw new Error("只支持 8bit RGBA / 索引色 PNG");
  const raw = zlib.inflateSync(Buffer.concat(idat));
  const channels = colorType === 6 ? 4 : 1;
  const stride = Math.ceil((w * channels * bitDepth) / 8);
  const src = Buffer.alloc(h * stride);
  let p = 0;
  for (let y = 0; y < h; y++) {
    const ft = raw[p++];
    const line = raw.subarray(p, p + stride); p += stride;
    const cur = src.subarray(y * stride, (y + 1) * stride);
    const prev = y > 0 ? src.subarray((y - 1) * stride, y * stride) : Buffer.alloc(stride);
    for (let x = 0; x < stride; x++) {
      const a = x >= 4 ? cur[x - 4] : 0, b = prev[x], c = x >= 4 ? prev[x - 4] : 0;
      let v = line[x];
      if (ft === 1) v = (v + a) & 255;
      else if (ft === 2) v = (v + b) & 255;
      else if (ft === 3) v = (v + ((a + b) >> 1)) & 255;
      else if (ft === 4) {
        const pp = a + b - c, pa = Math.abs(pp - a), pb = Math.abs(pp - b), pc = Math.abs(pp - c);
        v = (v + (pa <= pb && pa <= pc ? a : pb <= pc ? b : c)) & 255;
      }
      cur[x] = v;
    }
  }
  // 统一展开成 RGBA
  const px = Buffer.alloc(w * h * 4);
  for (let y = 0; y < h; y++) for (let x = 0; x < w; x++) {
    const o = (y * w + x) * 4;
    if (colorType === 6) {
      const i = y * stride + x * 4;
      px[o] = src[i]; px[o + 1] = src[i + 1]; px[o + 2] = src[i + 2]; px[o + 3] = src[i + 3];
    } else {
      const idx = src[y * stride + x];
      px[o] = palette[idx * 3]; px[o + 1] = palette[idx * 3 + 1]; px[o + 2] = palette[idx * 3 + 2];
      px[o + 3] = transparency && idx < transparency.length ? transparency[idx] : 255;
    }
  }
  return { w, h, px };
}
const CRC_TABLE = (() => {
  const t = new Int32Array(256);
  for (let n = 0; n < 256; n++) { let c = n; for (let k = 0; k < 8; k++) c = c & 1 ? 0xEDB88320 ^ (c >>> 1) : c >>> 1; t[n] = c; }
  return t;
})();
function crc32(buf) { let c = -1; for (let i = 0; i < buf.length; i++) c = CRC_TABLE[(c ^ buf[i]) & 255] ^ (c >>> 8); return (c ^ -1) >>> 0; }
function chunk(type, data) {
  const out = Buffer.alloc(data.length + 12);
  out.writeUInt32BE(data.length, 0);
  out.write(type, 4, "ascii");
  data.copy(out, 8);
  out.writeUInt32BE(crc32(out.subarray(4, 8 + data.length)), 8 + data.length);
  return out;
}
function encodePng(w, h, px) {
  const stride = w * 4;
  const raw = Buffer.alloc(h * (stride + 1));
  for (let y = 0; y < h; y++) { raw[y * (stride + 1)] = 0; px.copy(raw, y * (stride + 1) + 1, y * stride, (y + 1) * stride); }
  const ihdr = Buffer.alloc(13);
  ihdr.writeUInt32BE(w, 0); ihdr.writeUInt32BE(h, 4); ihdr[8] = 8; ihdr[9] = 6;
  return Buffer.concat([
    Buffer.from([0x89, 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A]),
    chunk("IHDR", ihdr),
    chunk("IDAT", zlib.deflateSync(raw, { level: 9 })),
    chunk("IEND", Buffer.alloc(0)),
  ]);
}

// ---------------------------------------------------------------- 画布
class Sprite {
  constructor(pixels) { this.px = pixels; }
  static blank() { return new Sprite(Buffer.alloc(FRAME_BYTES)); }
  static from(s) { return new Sprite(Buffer.from(s.px)); }
  idx(x, y) { return (y * T + x) * 4; }
  get(x, y) { const i = this.idx(x, y); return [this.px[i], this.px[i + 1], this.px[i + 2], this.px[i + 3]]; }
  set(x, y, r, g, b, a = 255) {
    if (x < 0 || y < 0 || x >= T || y >= T) return this;
    const i = this.idx(x, y); this.px[i] = r; this.px[i + 1] = g; this.px[i + 2] = b; this.px[i + 3] = a; return this;
  }
  setHex(x, y, hex) { const c = hexToRgb(hex); return this.set(x, y, c[0], c[1], c[2], 255); }
  opaque(x, y) { return this.get(x, y)[3] >= 16; }
  map(fn) {
    for (let y = 0; y < T; y++) for (let x = 0; x < T; x++) {
      const [r, g, b, a] = this.get(x, y);
      if (a < 16) continue;
      const o = fn(r, g, b, a, x, y);
      this.set(x, y, o[0], o[1], o[2], o[3] === undefined ? a : o[3]);
    }
    return this;
  }
  /** 把 src 的不透明像素盖到自己身上（忽略自己原有的透明度） */
  stamp(src) {
    for (let y = 0; y < T; y++) for (let x = 0; x < T; x++) {
      const [r, g, b, a] = src.get(x, y);
      if (a >= 16) this.set(x, y, r, g, b, a);
    }
    return this;
  }
}

const hexToRgb = (s) => [parseInt(s.slice(1, 3), 16), parseInt(s.slice(3, 5), 16), parseInt(s.slice(5, 7), 16)];
const lum = (r, g, b) => (r * 0.3 + g * 0.4 + b * 0.3) / 255;
const clamp = (v) => v < 0 ? 0 : v > 255 ? 255 : Math.round(v);

// ---------------------------------------------------------------- AE2 色阶
// 取样自 appliedenergistics2-19.2.18.jar：
//   ROCK  = sky_dust.png 实际像素（原陨矿杂质用的就是这套灰绿）
//   STEEL = cell_component_1k/256k.png 实际像素（AE2 的“纯净/元件”冷灰紫）
const ROCK = ["#0d0f0d", "#1a1c1a", "#212222", "#292b29", "#2a2f2c", "#323835", "#3a423a", "#454d45", "#575e54", "#7d8878"];
const STEEL = ["#141419", "#2a2a38", "#413f54", "#4d4d67", "#696d88", "#878fa5", "#9a9fb4", "#adb0c4", "#cbccd4", "#f2f2f2"];
// 粉/紫两套：中高段整体提亮，否则在 16px 下会读成「黑块带点色」而不是「染梦/热寂」
const PINK = ["#1a0a14", "#2e1024", "#451734", "#5e1f47", "#7d2a5e", "#a1377a", "#c94a9c", "#e76fc0", "#ffa3dd", "#ffd9f2"];
const PURPLE = ["#150e22", "#221735", "#2f2049", "#3f2b60", "#52377c", "#6a479c", "#8659bf", "#a97ce0", "#cfa8f5", "#eddcff"];
const ACC = {
  blue: "#9cd3ff",
  cyan: "#daffff",
  green: "#a1ff9c",
  mint: "#70ba79",
  steel: "#708cba",
  white: "#f2f2f2",
  pink: "#ff7fd4",
  purple: "#b46cff",
};

/**
 * AE2 化：量化色阶 + 右下描边 + 左上受光边。
 * min/max 由调用方传入 —— 动画的每一帧必须共用同一组归一化范围，
 * 否则逐帧重新归一化会让整张图在帧之间“呼吸”，看起来像在闪。
 */
function ae2ify(sprite, ramp, range) {
  const s = Sprite.from(sprite);
  let lo = range ? range[0] : 1;
  let hi = range ? range[1] : 0;
  if (!range) {
    for (let y = 0; y < T; y++) for (let x = 0; x < T; x++) {
      if (!s.opaque(x, y)) continue;
      const [r, g, b] = s.get(x, y);
      const L = lum(r, g, b);
      if (L < lo) lo = L;
      if (L > hi) hi = L;
    }
    if (hi - lo < 0.001) hi = lo + 0.001;
  }
  const span = hi - lo;
  // 1) 量化：0 号留给描边，1..last 按亮度分配
  const top = ramp.length - 1;
  for (let y = 0; y < T; y++) for (let x = 0; x < T; x++) {
    if (!s.opaque(x, y)) continue;
    const [r, g, b] = s.get(x, y);
    const t = Math.min(1, Math.max(0, (lum(r, g, b) - lo) / span));
    const idx = 1 + Math.round(t * (top - 1));
    s.setHex(x, y, ramp[idx]);
  }
  // 2) 描边：右下侧邻接透明 → 最暗
  const edge = [];
  for (let y = 0; y < T; y++) for (let x = 0; x < T; x++) {
    if (!s.opaque(x, y)) continue;
    const right = x + 1 >= T || !s.opaque(x + 1, y);
    const down = y + 1 >= T || !s.opaque(x, y + 1);
    if (right || down) edge.push([x, y]);
  }
  for (const [x, y] of edge) s.setHex(x, y, ramp[0]);
  // 3) 受光边：左上侧邻接透明 → 最亮（描边优先，所以放在描边之后但跳过描边格）
  const rim = [];
  for (let y = 0; y < T; y++) for (let x = 0; x < T; x++) {
    if (!s.opaque(x, y)) continue;
    if (edge.some(([ex, ey]) => ex === x && ey === y)) continue;
    const left = x - 1 < 0 || !s.opaque(x - 1, y);
    const up = y - 1 < 0 || !s.opaque(x, y - 1);
    if (left || up) rim.push([x, y]);
  }
  for (const [x, y] of rim) s.setHex(x, y, ramp[top]);
  return { sprite: s, range: [lo, hi] };
}
// ---------------------------------------------------------------- 输出
const out = [];
function emit(name, sprite) {
  fs.writeFileSync(path.join(OUT_DIR, name + ".png"), encodePng(T, T, sprite.px));
  const mc = path.join(OUT_DIR, name + ".png.mcmeta");
  if (fs.existsSync(mc)) fs.unlinkSync(mc);
  out.push(name);
}
function emitAnimated(name, frames, frametime) {
  const h = T * frames.length;
  const combined = Buffer.alloc(T * h * 4);
  frames.forEach((fr, i) => combined.set(fr.px, i * FRAME_BYTES));
  fs.writeFileSync(path.join(OUT_DIR, name + ".png"), encodePng(T, h, combined));
  fs.writeFileSync(path.join(OUT_DIR, name + ".png.mcmeta"),
    JSON.stringify({ animation: { frametime } }, null, 2) + "\n");
  out.push(name + " (animated " + frames.length + "f)");
}

// ---------------------------------------------------------------- 3x5 角标
// 只放右上角。右下角是原版渲染堆叠数量的位置，放那儿会和「×64」叠在一起。
// AE2 风格：纯白字 + 1px 深描边，不加底板（底板会像一块贴上去的灰砖）。
const DIGITS = {
  "1": ["..#", ".##", "..#", "..#", "..#"],
  "2": ["##.", "..#", "##.", "#..", "###"],
  "3": ["##.", "..#", ".##", "..#", "##."],
  "4": ["#.#", "#.#", "###", "..#", "..#"],
  "5": ["###", "#..", "##.", "..#", "##."],
  "6": ["##.", "#..", "###", "#.#", "###"],
  "7": ["###", "..#", "..#", "..#", "..#"],
  "8": ["###", "#.#", "###", "#.#", "###"],
  "9": ["###", "#.#", "###", "..#", "..#"],
};
function badge(s, n) {
  const g = DIGITS[String(n)];
  if (!g) return s;
  const ox = 11, oy = 0;
  const lit = [];
  for (let y = 0; y < 5; y++) for (let x = 0; x < 3; x++) if (g[y][x] === "#") lit.push([ox + x, oy + y]);
  // 描边：字周围一圈（不覆盖字形本身）
  const isLit = (x, y) => lit.some(([lx, ly]) => lx === x && ly === y);
  for (const [x, y] of lit) {
    for (const [dx, dy] of [[1, 0], [-1, 0], [0, 1], [0, -1], [1, 1], [-1, -1], [1, -1], [-1, 1]]) {
      const nx = x + dx, ny = y + dy;
      if (isLit(nx, ny)) continue;
      s.setHex(nx, ny, ROCK[0]);
    }
  }
  for (const [x, y] of lit) s.setHex(x, y, ACC.white);
  return s;
}

// ---------------------------------------------------------------- 压缩环
// AE2 的 cell_component_1k/4k/16k/64k/256k 用**内部纹样**表达等级，而不是数字。
// 这里同理：等级越高，核心越“压紧”—— 同心环数量与亮度都随等级上涨。
function compressionRings(s, n, accent) {
  const cx = 7.5, cy = 7.5;
  const rings = Math.min(n, 4);
  // 1-3 / 4-6 / 7-9 三段用不同色相，光看环的颜色就能估出量级
  accent = n <= 3 ? ROCK[8] : n <= 6 ? accent : ACC.cyan;
  for (let i = 1; i <= rings; i++) {
    const r = 0.9 + i * 1.15;
    const steps = Math.max(8, Math.round(r * 8));
    for (let k = 0; k < steps; k++) {
      const a = (k / steps) * Math.PI * 2;
      const x = Math.round(cx + Math.cos(a) * r);
      const y = Math.round(cy + Math.sin(a) * r);
      if (x < 0 || y < 0 || x >= T || y >= T) continue;
      if (!s.opaque(x, y)) continue;
      // 只画环的一部分（断续），否则整块会变成靶心
      if ((k + i) % 3 === 0) continue;
      s.setHex(x, y, i === rings ? accent : ROCK[Math.min(ROCK.length - 1, 5 + i)]);
    }
  }
  // 核心
  if (n >= 5) {
    for (const [x, y] of [[7, 7], [8, 7], [7, 8], [8, 8]]) if (s.opaque(x, y)) s.setHex(x, y, accent);
  }
  return s;
}

// ---------------------------------------------------------------- 基准图
const basePng = decodePng(fs.readFileSync(BASE_PNG));
if (basePng.w !== T || basePng.h !== T) throw new Error("基准图必须是 16x16");
const BASE = new Sprite(Buffer.from(basePng.px));

// =====================================================================
//  原始人列计算版 / 原始人列处理器 —— **由作者手绘，本生成器不碰**
// ---------------------------------------------------------------------
//  这两张图（assets/entropy_tech/textures/item/entropy_calc_tablet.png 与
//  entropy_processor.png）由 Maixr 本人手绘。生成器**故意不再输出它们** ——
//  否则任何一次重跑都会把手绘图覆盖掉。
//
//  这里保留参照物与配色，方便需要时手工取用：
//    tools/ae2_ref/calculation_processor.png  AE2 成品处理器（形状参考）
//    tools/ae2_ref/printed_silicon.png        AE2 裸印版（形状参考）
//    青铜—土黄色阶（手绘时可直接抄）：
//      #120b03 #241505 #33200a #452a0c #5c3710 #6e4715 #8f6120 #b0802f #d0a552 #e8c86a #f7ecc0
// =====================================================================

// ---- 1. 陨矿杂质：原图原样（它本来就是 sky_dust 那套色阶，已经 AE2） ----
emit("yunkuang_zazhi", Sprite.from(BASE));

// ---- 2. 压缩陨矿 x1..x9 ----
const rockRange = ae2ify(BASE, ROCK).range;
for (let n = 1; n <= 9; n++) {
  const q = ae2ify(BASE, ROCK, rockRange).sprite;
  // 等级越高整体越“密”：把暗部往上提一档
  q.map((r, g, b) => {
    const idx = ROCK.findIndex((h) => hexToRgb(h).join() === [r, g, b].join());
    const up = Math.min(ROCK.length - 1, idx + Math.floor(n / 3));
    return hexToRgb(ROCK[up]);
  });
  compressionRings(q, n, ACC.steel);
  badge(q, n);
  emit("compressed_yunkuang_" + n + "x", q);
}

// ---- 3. 陨矿纯质 + 压缩纯质 x1..x9（走 AE2 的冷灰紫阶 = “纯净” ）----
const steelRange = [0.02, 0.55];
const pureBase = ae2ify(BASE, STEEL, steelRange).sprite;
emit("pure_yunkuang", Sprite.from(pureBase));
for (let n = 1; n <= 9; n++) {
  const q = ae2ify(BASE, STEEL, steelRange).sprite;
  q.map((r, g, b) => {
    const idx = STEEL.findIndex((h) => hexToRgb(h).join() === [r, g, b].join());
    const up = Math.min(STEEL.length - 1, idx + Math.floor(n / 2));
    return hexToRgb(STEEL[up]);
  });
  compressionRings(q, n, ACC.blue);
  badge(q, n);
  emit("pure_yunkuang_" + n + "x", q);
}

// ---- 4. 染梦陨：粉色的“染梦化”陨矿杂质 ----
{
  // 归一化范围收紧到原图的中高段，让粉色调真正落到 PINK 阶的亮部
  const q = ae2ify(BASE, PINK, [0.05, 0.32]).sprite;
  // 两三颗高饱和粉点，AE2 式的点缀
  for (const [x, y] of [[4, 5], [10, 9], [6, 11]]) if (q.opaque(x, y)) q.setHex(x, y, ACC.pink);
  emit("dyedream_yunkuang", q);
}

// ---- 5. 春秋陨：陨石粉材质的时钟 ----
// 结构照抄原版 clock（14px 圆盘：外描边 → 环带 → 内侧投影 → 盘面 → 指针 → 中心点），
// 但颜色全部来自 ROCK 阶，并且走同一套 quantize/描边/受光边。
{
  const raw = Sprite.blank();
  const cx = 7.5, cy = 7.5;
  const sample = (x, y) => {
    if (BASE.opaque(x, y)) return BASE.get(x, y);
    for (let r = 1; r <= 8; r++) {
      for (let dy = -r; dy <= r; dy++) for (let dx = -r; dx <= r; dx++) {
        const nx = x + dx, ny = y + dy;
        if (nx < 0 || ny < 0 || nx >= T || ny >= T) continue;
        if (BASE.opaque(nx, ny)) return BASE.get(nx, ny);
      }
    }
    return [41, 43, 41, 255];
  };
  for (let y = 0; y < T; y++) for (let x = 0; x < T; x++) {
    const dx = x - cx, dy = y - cy;
    const d = Math.hypot(dx, dy);
    if (d > 7.15) continue;
    const [r, g, b] = sample(x, y);
    // 环带与盘面的亮度差靠**乘系数**表达，再交给 quantize 落到色阶上
    let k = 1.0;
    if (d > 6.15) k = 0.55;        // 外描边
    else if (d > 5.25) k = 3.2;    // 环带（受光的一圈）
    else if (d > 5.00) k = 1.8;    // 细高光
    else if (d > 4.70) k = 0.7;    // 内侧投影
    else k = 1.15;                 // 盘面
    if (d > 4.70 && dx + dy > 4.2) k *= 0.8;   // 右下压深
    raw.set(x, y, clamp(r * k), clamp(g * k), clamp(b * k), 255);
  }
  const q = ae2ify(raw, ROCK, [0.02, 0.42]).sprite;
  // 指针与中心点：AE2 用近白做高光
  for (let y = 4; y <= 7; y++) if (q.opaque(7, y)) q.setHex(7, y, ACC.white);
  for (let i = 1; i <= 3; i++) if (q.opaque(7 + i, 7 + i)) q.setHex(7 + i, 7 + i, ROCK[8]);
  for (let x = 8; x <= 10; x++) if (q.opaque(x, 7)) q.setHex(x, 7, ROCK[8]);
  for (const [x, y] of [[7, 7], [8, 7], [7, 8], [8, 8]]) q.setHex(x, y, ACC.white);
  emit("chrono_yunkuang", q);
}

// ---- 6. 逆熵陨：绿色像素向上冒（8 帧） ----
{
  const frames = [];
  for (let f = 0; f < 8; f++) {
    const q = ae2ify(BASE, ROCK, rockRange).sprite;
    const cols = [4, 6, 8, 10, 12];
    cols.forEach((x, i) => {
      for (let k = 0; k < 2; k++) {
        const t = (f + i * 1.7 + k * 5.5) % 16;
        const y = Math.round(14 - t);
        if (y < 0 || y >= T) continue;
        const col = k === 0 ? ACC.green : ACC.mint;
        if (q.opaque(x, y)) q.setHex(x, y, col);
        else q.set(x, y, ...hexToRgb(col), k === 0 ? 210 : 140);
      }
    });
    frames.push(q);
  }
  emitAnimated("negentropy_yunkuang", frames, 2);
}

// ---- 7. 过载陨：粉色镶边的陨矿杂质（闪电科技式高饱和边） ----
{
  const q = ae2ify(BASE, ROCK, rockRange).sprite;
  // 沿剪影描一圈粉边（AE2 风格：1px 硬边，不做渐变）
  const rimPx = [];
  for (let y = 0; y < T; y++) for (let x = 0; x < T; x++) {
    if (q.opaque(x, y)) continue;
    const near = [[1, 0], [-1, 0], [0, 1], [0, -1]].some(([dx, dy]) => {
      const nx = x + dx, ny = y + dy;
      return nx >= 0 && ny >= 0 && nx < T && ny < T && q.opaque(nx, ny);
    });
    if (near) rimPx.push([x, y]);
  }
  for (const [x, y] of rimPx) q.setHex(x, y, ACC.pink);
  // 再给内侧一点粉高光，让“过载”有厚度
  for (const [x, y] of [[6, 5], [7, 5], [10, 9]]) if (q.opaque(x, y)) q.setHex(x, y, ACC.white);
  emit("overload_yunkuang", q);
}

// ---- 8. 活性陨：初版配色（深色石块 + 青蓝/浅绿碎光），4 帧呼吸 ----
// 碎光点的坐标与颜色是从 0.3.4 版 jar 里的初版第 0 帧原样取出来的，
// 所以外观就是「初版」，只是把当年写坏的空帧换成了 4 帧亮度呼吸。
{
  const SPECKS = [
    [7, 6, 0x99, 0xd9, 0xf5], // 浅蓝
    [7, 9, 0x9e, 0xff, 0x98], // 亮绿
    [4, 10, 0x6f, 0xc0, 0x77], // 中绿
    [10, 10, 0x6f, 0x93, 0xb5], // 中蓝
    [5, 12, 0x99, 0xd9, 0xf5], // 浅蓝
    [7, 14, 0x9e, 0xff, 0x98], // 亮绿
  ];
  // 8 帧：先慢慢亮起来，然后「眨」一下（碎光几乎全灭一帧），再亮回来
  const BREATH = [1.0, 0.9, 0.72, 0.45, 0.1, 0.45, 0.75, 0.95];
  const frames = [];
  for (const k of BREATH) {
    const q = ae2ify(BASE, ROCK, rockRange).sprite;
    for (const [x, y, r, g, b] of SPECKS) {
      q.set(x, y, Math.round(r * k), Math.round(g * k), Math.round(b * k), 255);
    }
    frames.push(q);
  }
  emitAnimated("living_yunkuang", frames, 3);
}

// ---- 9. 坍缩陨：被压成二维的陨石盘 ----
{
  const raw = Sprite.blank();
  const cx = 7.5, cy = 8.0, RX = 7.2, RY = 3.4;
  for (let y = 0; y < T; y++) for (let x = 0; x < T; x++) {
    const dx = (x - cx) / RX, dy = (y - cy) / RY;
    const d = dx * dx + dy * dy;
    if (d > 1.0) continue;
    const [r, g, b] = BASE.opaque(x, y) ? BASE.get(x, y) : [41, 43, 41, 255];
    const depth = 1 - Math.sqrt(d);
    raw.set(x, y, clamp(r * (0.6 + depth * 1.4)), clamp(g * (0.6 + depth * 1.4)), clamp(b * (0.6 + depth * 1.4)), 255);
  }
  const q = ae2ify(raw, ROCK, [0.02, 0.4]).sprite;
  for (const [x, y] of [[4, 7], [7, 6], [10, 7], [6, 9], [9, 9]]) if (q.opaque(x, y)) q.setHex(x, y, ACC.blue);
  emit("collapse_yunkuang", q);
}

// ---- 10. 鸿蒙陨：陨石粉材质的无尽奇点 ----
{
  const raw = Sprite.blank();
  const cx = 7.5, cy = 7.5;
  for (let y = 0; y < T; y++) for (let x = 0; x < T; x++) {
    const dx = x - cx, dy = y - cy;
    const d = Math.hypot(dx, dy);
    if (d > 7.6) continue;
    const ang = Math.atan2(dy, dx);
    const arm = Math.max(Math.cos(ang - d * 1.25), Math.cos(ang - d * 1.25 + Math.PI));
    const armAmt = Math.pow(Math.max(0, arm), 3);
    const ring = 0.5 + 0.5 * Math.cos(d * 1.9 + 0.6);
    const v = Math.min(1, 0.10 + 0.45 * ring + 0.75 * armAmt);
    raw.set(x, y, clamp(v * 200), clamp(v * 215), clamp(v * 200), 255);
  }
  const q = ae2ify(raw, STEEL, [0.05, 0.85]).sprite;
  for (const [x, y] of [[7, 7], [8, 7], [7, 8], [8, 8]]) q.setHex(x, y, ACC.white);
  for (const [x, y] of [[7, 6], [6, 7], [9, 7], [8, 9]]) q.setHex(x, y, ACC.cyan);
  emit("primordial_yunkuang", q);
}

// ---- 11. 终焉陨：紫色的热寂式动态陨石（强脉动 + 向心坍缩灰烬，8 帧） ----
{
  const N = 8;
  const frames = [];
  for (let f = 0; f < N; f++) {
    const ph = (f / N) * Math.PI * 2;
    const pulse = 0.5 + 0.5 * Math.sin(ph);
    const raw = Sprite.from(BASE).map((r, g, b, a, x, y) => {
      const local = 0.55 + 0.45 * Math.sin(ph + (x + y) * 0.5);
      const k = 0.55 + 0.95 * pulse + 0.25 * local;
      return [clamp(r * k), clamp(g * k), clamp(b * k)];
    });
    const q = ae2ify(raw, PURPLE, [0.02, 0.5]).sprite;
    for (let i = 0; i < 3; i++) {
      const t = ((f / N) + i / 3) % 1;
      const rr = 7.5 - t * 6.0;
      const ang = ph * 2 + i * 2.094;
      const x = Math.round(7.5 + Math.cos(ang) * rr);
      const y = Math.round(7.5 + Math.sin(ang) * rr);
      q.setHex(x, y, t < 0.5 ? ACC.cyan : ACC.purple);
    }
    frames.push(q);
  }
  emitAnimated("finale_yunkuang", frames, 2);
}

// ---------------------------------------------------------------- 预览拼版
{
  const S = 8, GAP = 3, COLS = 10;
  const names = out.map((n) => n.replace(/\s*\(animated[^)]*\)/, ""));
  const rows = Math.ceil(names.length / COLS);
  const cell = T * S + GAP;
  const W = COLS * cell + GAP, H = rows * cell + GAP;
  const sheet = Buffer.alloc(W * H * 4);
  for (let y = 0; y < H; y++) for (let x = 0; x < W; x++) {
    const i = (y * W + x) * 4;
    sheet[i] = 40; sheet[i + 1] = 42; sheet[i + 2] = 46; sheet[i + 3] = 255;
  }
  names.forEach((name, k) => {
    const cx = GAP + (k % COLS) * cell, cy = GAP + Math.floor(k / COLS) * cell;
    const full = decodePng(fs.readFileSync(path.join(OUT_DIR, name + ".png")));
    for (let y = 0; y < T * S; y++) for (let x = 0; x < T * S; x++) {
      const si = (Math.floor(y / S) * full.w + Math.floor(x / S)) * 4;
      if (full.px[si + 3] < 16) continue;
      const i = ((cy + y) * W + (cx + x)) * 4;
      sheet[i] = full.px[si]; sheet[i + 1] = full.px[si + 1]; sheet[i + 2] = full.px[si + 2]; sheet[i + 3] = 255;
    }
    if (out[k].includes("animated")) {
      for (let x = -1; x <= T * S; x++) for (const yy of [-1, T * S]) {
        const px = cx + x, py = cy + yy;
        if (px < 0 || py < 0 || px >= W || py >= H) continue;
        const i = (py * W + px) * 4; sheet[i] = 90; sheet[i + 1] = 200; sheet[i + 2] = 220; sheet[i + 3] = 255;
      }
      for (let y = -1; y <= T * S; y++) for (const xx of [-1, T * S]) {
        const px = cx + xx, py = cy + y;
        if (px < 0 || py < 0 || px >= W || py >= H) continue;
        const i = (py * W + px) * 4; sheet[i] = 90; sheet[i + 1] = 200; sheet[i + 2] = 220; sheet[i + 3] = 255;
      }
    }
  });
  fs.writeFileSync(path.join(ROOT, "tools/_contact_sheet.png"), encodePng(W, H, sheet));
}

console.log("生成 " + out.length + " 张贴图（AE2 风格）");