// 把全部动画贴图逐帧铺开成一张对照图（tools/_anim_filmstrip.png），用于人工检查"到底动没动"。
// 单独成一个工具，是因为静态看单张 PNG 根本看不出动画好坏 —— 上一轮就是这么漏过去的。
import zlib from "node:zlib";
import fs from "node:fs";
import path from "node:path";
import url from "node:url";

const ROOT = path.resolve(path.dirname(url.fileURLToPath(import.meta.url)), "..");
const DIR = path.join(ROOT, "src/main/resources/assets/entropy_tech/textures/item");
const T = 16, S = 5, GAP = 4, PAD = 8;

function decode(buf) {
  let off = 8, w = 0, h = 0, ct = 6;
  const idat = [];
  while (off < buf.length) {
    const len = buf.readUInt32BE(off);
    const type = buf.toString("ascii", off + 4, off + 8);
    const data = buf.subarray(off + 8, off + 8 + len);
    if (type === "IHDR") { w = data.readUInt32BE(0); h = data.readUInt32BE(4); ct = data[9]; }
    else if (type === "IDAT") idat.push(Buffer.from(data));
    else if (type === "IEND") break;
    off += 12 + len;
  }
  const raw = zlib.inflateSync(Buffer.concat(idat));
  const stride = w * 4;
  const out = Buffer.alloc(h * stride);
  let p = 0;
  for (let y = 0; y < h; y++) {
    const ft = raw[p++]; const line = raw.subarray(p, p + stride); p += stride;
    const cu = out.subarray(y * stride, (y + 1) * stride);
    const pv = y > 0 ? out.subarray((y - 1) * stride, y * stride) : Buffer.alloc(stride);
    for (let x = 0; x < stride; x++) {
      const a = x >= 4 ? cu[x - 4] : 0, b = pv[x], c = x >= 4 ? pv[x - 4] : 0;
      let v = line[x];
      if (ft === 1) v = (v + a) & 255; else if (ft === 2) v = (v + b) & 255;
      else if (ft === 3) v = (v + ((a + b) >> 1)) & 255;
      else if (ft === 4) { const pp = a + b - c, pa = Math.abs(pp - a), pb = Math.abs(pp - b), pc = Math.abs(pp - c); v = (v + (pa <= pb && pa <= pc ? a : pb <= pc ? b : c)) & 255; }
      cu[x] = v;
    }
  }
  return { h, stride, px: out };
}
const TABLE = (() => { const t = new Int32Array(256); for (let n = 0; n < 256; n++) { let c = n; for (let k = 0; k < 8; k++) c = c & 1 ? 0xEDB88320 ^ (c >>> 1) : c >>> 1; t[n] = c; } return t; })();
const crc32 = (b) => { let c = -1; for (let i = 0; i < b.length; i++) c = TABLE[(c ^ b[i]) & 255] ^ (c >>> 8); return (c ^ -1) >>> 0; };
const chunk = (type, data) => { const o = Buffer.alloc(data.length + 12); o.writeUInt32BE(data.length, 0); o.write(type, 4, "ascii"); data.copy(o, 8); o.writeUInt32BE(crc32(o.subarray(4, 8 + data.length)), 8 + data.length); return o; };
function encode(w, h, px) {
  const stride = w * 4; const raw = Buffer.alloc(h * (stride + 1));
  for (let y = 0; y < h; y++) px.copy(raw, y * (stride + 1) + 1, y * stride, (y + 1) * stride);
  const ihdr = Buffer.alloc(13); ihdr.writeUInt32BE(w, 0); ihdr.writeUInt32BE(h, 4); ihdr[8] = 8; ihdr[9] = 6;
  return Buffer.concat([Buffer.from([0x89,0x50,0x4E,0x47,0x0D,0x0A,0x1A,0x0A]), chunk("IHDR", ihdr), chunk("IDAT", zlib.deflateSync(raw, { level: 9 })), chunk("IEND", Buffer.alloc(0))]);
}

const files = fs.readdirSync(DIR).filter((f) => f.endsWith(".png.mcmeta")).sort();
const sheets = files.map((f) => ({ name: f.replace(".png.mcmeta", ""), d: decode(fs.readFileSync(path.join(DIR, f.replace(".mcmeta", "")))) }));
const maxFrames = Math.max(...sheets.map((s) => s.d.h / T));
const W = PAD * 2 + maxFrames * (T * S + GAP);
const H = PAD * 2 + sheets.length * (T * S + GAP);
const out = Buffer.alloc(W * H * 4);
for (let i = 0; i < W * H; i++) { out[i*4]=16; out[i*4+1]=18; out[i*4+2]=22; out[i*4+3]=255; }
sheets.forEach((s, r) => {
  const n = s.d.h / T;
  for (let f = 0; f < n; f++) {
    const ox = PAD + f * (T * S + GAP), oy = PAD + r * (T * S + GAP);
    for (let y = 0; y < T * S; y++) for (let x = 0; x < T * S; x++) {
      const si = (f * T + Math.floor(y / S)) * s.d.stride + Math.floor(x / S) * 4;
      if (s.d.px[si + 3] < 16) continue;
      const dx = ox + x, dy = oy + y;
      if (dx < 0 || dy < 0 || dx >= W || dy >= H) continue;
      const i = (dy * W + dx) * 4;
      out[i] = s.d.px[si]; out[i+1] = s.d.px[si+1]; out[i+2] = s.d.px[si+2]; out[i+3] = 255;
    }
  }
});
const dest = path.join(ROOT, "tools/_anim_filmstrip.png");
fs.writeFileSync(dest, encode(W, H, out));

// 同时给出可量化的「帧间变化」，避免只看图凭感觉
console.log("逐帧平均色差（相对第 0 帧，0~255）：");
for (const s of sheets) {
  const n = s.d.h / T;
  const diffs = [];
  for (let k = 1; k < n; k++) {
    let sum = 0, cnt = 0;
    for (let y = 0; y < T; y++) for (let x = 0; x < T; x++) {
      const i0 = y * s.d.stride + x * 4, i1 = (k * T + y) * s.d.stride + x * 4;
      for (let c = 0; c < 3; c++) { sum += Math.abs(s.d.px[i0 + c] - s.d.px[i1 + c]); cnt++; }
    }
    diffs.push(Math.round(sum / cnt));
  }
  console.log("  " + s.name.padEnd(26) + " " + n + "f  最大帧差 " + Math.max(...diffs) + "  [" + diffs.join(",") + "]");
}
console.log("总览图：" + dest + " (" + W + "x" + H + ")");
