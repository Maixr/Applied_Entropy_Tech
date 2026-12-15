// 逐像素打印一张 16x16 PNG（十六进制 + 坐标），用于把手工像素表搬进生成器。
// 用法: node tools/dump_pixels.mjs <png>
import fs from "node:fs";
import zlib from "node:zlib";

function readPng(b) {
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

const { w, px } = readPng(fs.readFileSync(process.argv[2]));
const hex = (v) => v.toString(16).padStart(2, "0");
const out = [];
for (let y = 0; y < 16; y++) {
  for (let x = 0; x < 16; x++) {
    const i = (y * w + x) * 4;
    const a = px[i + 3];
    if (a === 0) continue;
    out.push("    [" + x + ", " + y + ", \"#" + hex(px[i]) + hex(px[i + 1]) + hex(px[i + 2]) + "\"],");
  }
}
console.log(out.join("\n"));
