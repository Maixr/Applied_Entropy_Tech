// 把一张（可能带 mcmeta 动画的）16x16 贴图按帧铺开、放大 8 倍，输出一张预览图。
// 用法: node tools/preview_frames.mjs <输入png> <输出png>
// 存在的理由：动画贴图曾经因为帧偏移写错而全部糊掉，只看单帧 PNG 发现不了。
import fs from "node:fs";
import zlib from "node:zlib";

function readPng(b) {
  let p = 8, w = 0, h = 0;
  const idat = [];
  while (p < b.length) {
    const len = b.readUInt32BE(p);
    const type = b.toString("ascii", p + 4, p + 8);
    const data = b.subarray(p + 8, p + 8 + len);
    if (type === "IHDR") {
      w = data.readUInt32BE(0);
      h = data.readUInt32BE(4);
      if (data[9] !== 6) throw new Error("只支持 RGBA(6)，实际是 " + data[9]);
    }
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
function writePng(path, w, h, rgba) {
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
  const png = Buffer.concat([
    Buffer.from([137, 80, 78, 71, 13, 10, 26, 10]),
    chunk("IHDR", ihdr),
    chunk("IDAT", zlib.deflateSync(Buffer.concat(rows), { level: 9 })),
    chunk("IEND", Buffer.alloc(0)),
  ]);
  fs.writeFileSync(path, png);
}

const [src, dst, scaleArg] = process.argv.slice(2);
const S = Number(scaleArg || 8);
const { w, h, px } = readPng(fs.readFileSync(src));
const frames = Math.max(1, Math.round(h / 16));
const gap = 6;
const W = frames * (16 * S + gap) + gap;
const H = 16 * S + gap * 2;
const out = Buffer.alloc(W * H * 4);
for (let i = 0; i < W * H; i++) out[i * 4] = 24, out[i * 4 + 1] = 24, out[i * 4 + 2] = 28, out[i * 4 + 3] = 255;
for (let f = 0; f < frames; f++) {
  for (let y = 0; y < 16; y++) for (let x = 0; x < 16; x++) {
    const si = ((f * 16 + y) * w + x) * 4;
    if (px[si + 3] === 0) continue;
    const ox = gap + f * (16 * S + gap), oy = gap;
    for (let sy = 0; sy < S; sy++) for (let sx = 0; sx < S; sx++) {
      const di = ((oy + y * S + sy) * W + (ox + x * S + sx)) * 4;
      out[di] = px[si]; out[di + 1] = px[si + 1]; out[di + 2] = px[si + 2]; out[di + 3] = 255;
    }
  }
}
writePng(dst, W, H, out);
console.log("frames=" + frames + " -> " + dst);
