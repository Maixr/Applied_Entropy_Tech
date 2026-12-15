// 生成「残陨矿」的方块贴图：拿原版钻石矿做底，把矿石像素重新上色成陨石粉的绿/蓝。
//
// 用法: node tools/gen_canyun_ore.mjs <vanilla目录> <输出目录>
//   例: node tools/gen_canyun_ore.mjs "C:/tmp/vanilla_tex/assets/minecraft/textures/block" src/main/resources/assets/entropy_tech/textures/block
//
// 做法（不是简单地叠色）：
//   1. 按「绿/蓝通道明显高于红」筛出矿石像素；
//   2. 对这些像素做连通域（flood fill）分组 —— 钻石矿是几簇矿脉，
//      按簇交替上绿/蓝，看起来才像两种矿共生，而不是随机噪点；
//   3. 每簇内部按原图亮度选色阶，保留钻石矿原来的体积感。
import fs from "node:fs";
import path from "node:path";
import zlib from "node:zlib";

const GREEN = ["#2f5a36", "#3f7a48", "#59a05f", "#70ba79", "#8ade90", "#a1ff9c"];
const BLUE = ["#2b4a63", "#3f5f7d", "#527fa3", "#6f93b5", "#86b6dd", "#9cd3ff"];

function readPng(file) {
  const b = fs.readFileSync(file);
  let p = 8, w = 0, h = 0;
  const idat = [];
  while (p < b.length) {
    const len = b.readUInt32BE(p);
    const type = b.toString("ascii", p + 4, p + 8);
    const data = b.subarray(p + 8, p + 8 + len);
    if (type === "IHDR") { w = data.readUInt32BE(0); h = data.readUInt32BE(4); }
    if (type === "IDAT") idat.push(data);
    p += 12 + len;
  }
  const raw = zlib.inflateSync(Buffer.concat(idat));
  const px = Buffer.alloc(w * h * 4);
  const stride = w * 4;
  for (let y = 0; y < h; y++) {
    const ft = raw[y * (stride + 1)];
    const row = raw.subarray(y * (stride + 1) + 1, y * (stride + 1) + 1 + stride);
    for (let x = 0; x < stride; x++) {
      const a = x >= 4 ? px[y * stride + x - 4] : 0;
      const bb = y > 0 ? px[(y - 1) * stride + x] : 0;
      const c = x >= 4 && y > 0 ? px[(y - 1) * stride + x - 4] : 0;
      let v = row[x];
      if (ft === 1) v += a;
      else if (ft === 2) v += bb;
      else if (ft === 3) v += (a + bb) >> 1;
      else if (ft === 4) {
        const pa = Math.abs(bb - c), pb = Math.abs(a - c), pc = Math.abs(a + bb - 2 * c);
        v += pa <= pb && pa <= pc ? a : pb <= pc ? bb : c;
      }
      px[y * stride + x] = v & 255;
    }
  }
  return { w, h, px };
}

function crc32(buf) {
  const t = [];
  let c;
  for (let n = 0; n < 256; n++) {
    c = n;
    for (let k = 0; k < 8; k++) c = c & 1 ? 0xedb88320 ^ (c >>> 1) : c >>> 1;
    t[n] = c >>> 0;
  }
  let crc = 0xffffffff;
  for (const b of buf) crc = t[(crc ^ b) & 255] ^ (crc >>> 8);
  return (crc ^ 0xffffffff) >>> 0;
}
function chunk(type, data) {
  const len = Buffer.alloc(4);
  len.writeUInt32BE(data.length);
  const td = Buffer.concat([Buffer.from(type, "ascii"), data]);
  const c = Buffer.alloc(4);
  c.writeUInt32BE(crc32(td));
  return Buffer.concat([len, td, c]);
}
function writePng(file, w, h, rgba) {
  const ihdr = Buffer.alloc(13);
  ihdr.writeUInt32BE(w, 0);
  ihdr.writeUInt32BE(h, 4);
  ihdr[8] = 8;
  ihdr[9] = 6;
  const rows = [];
  for (let y = 0; y < h; y++) {
    rows.push(Buffer.from([0]));
    rows.push(rgba.subarray(y * w * 4, (y + 1) * w * 4));
  }
  fs.writeFileSync(file, Buffer.concat([
    Buffer.from([137, 80, 78, 71, 13, 10, 26, 10]),
    chunk("IHDR", ihdr),
    chunk("IDAT", zlib.deflateSync(Buffer.concat(rows), { level: 9 })),
    chunk("IEND", Buffer.alloc(0)),
  ]));
}

const hex = (h) => [parseInt(h.slice(1, 3), 16), parseInt(h.slice(3, 5), 16), parseInt(h.slice(5, 7), 16)];

/** 矿石像素判定：绿或蓝通道明显高于红（钻石是青色的，石头背景三通道接近）。 */
function isOrePixel(r, g, b) {
  return Math.max(g - r, b - r) > 45;
}

function recolor(srcFile, dstFile) {
  const { w, h, px } = readPng(srcFile);
  const seen = new Int8Array(w * h);
  const out = Buffer.from(px);
  let cluster = 0;
  const report = [];

  for (let y = 0; y < h; y++) {
    for (let x = 0; x < w; x++) {
      const i = y * w + x;
      if (seen[i]) continue;
      const r = px[i * 4], g = px[i * 4 + 1], b = px[i * 4 + 2];
      if (!isOrePixel(r, g, b)) { seen[i] = 2; continue; }
      // flood fill 一簇
      const stack = [[x, y]];
      const members = [];
      seen[i] = 1;
      while (stack.length) {
        const [cx, cy] = stack.pop();
        members.push([cx, cy]);
        for (const [dx, dy] of [[1, 0], [-1, 0], [0, 1], [0, -1]]) {
          const nx = cx + dx, ny = cy + dy;
          if (nx < 0 || ny < 0 || nx >= w || ny >= h) continue;
          const ni = ny * w + nx;
          if (seen[ni]) continue;
          const nr = px[ni * 4], ng = px[ni * 4 + 1], nb = px[ni * 4 + 2];
          if (!isOrePixel(nr, ng, nb)) { seen[ni] = 2; continue; }
          seen[ni] = 1;
          stack.push([nx, ny]);
        }
      }
      const ramp = cluster % 2 === 0 ? GREEN : BLUE;
      report.push("簇" + cluster + "（" + (cluster % 2 === 0 ? "绿" : "蓝") + "）" + members.length + " 像素");
      for (const [mx, my] of members) {
        const mi = (my * w + mx) * 4;
        // 用原像素亮度当色阶索引，保留钻石矿的体积感
        const lum = (0.299 * px[mi] + 0.587 * px[mi + 1] + 0.114 * px[mi + 2]) / 255;
        const idx = Math.max(0, Math.min(ramp.length - 1, Math.round(lum * (ramp.length - 1))));
        const [nr, ng, nb] = hex(ramp[idx]);
        out[mi] = nr; out[mi + 1] = ng; out[mi + 2] = nb;
      }
      cluster++;
    }
  }
  writePng(dstFile, w, h, out);
  console.log(path.basename(dstFile) + " -> " + cluster + " 簇: " + report.join(", "));
}

const [srcDir, outDir] = process.argv.slice(2);
fs.mkdirSync(outDir, { recursive: true });
recolor(path.join(srcDir, "diamond_ore.png"), path.join(outDir, "canyun_ore.png"));
recolor(path.join(srcDir, "deepslate_diamond_ore.png"), path.join(outDir, "deepslate_canyun_ore.png"));
