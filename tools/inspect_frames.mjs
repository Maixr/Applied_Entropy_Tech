// 依次输出一张 16x16*N 动画贴图每一帧的不透明像素数（判断是不是有空帧/坏帧）。
// 用法: node tools/inspect_frames.mjs <png>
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

const file = process.argv[2];
const { w, h, px } = readPng(fs.readFileSync(file));
console.log("尺寸 " + w + "x" + h + "，帧数 " + h / 16);
for (let f = 0; f < h / 16; f++) {
  let opaque = 0;
  for (let y = 0; y < 16; y++) for (let x = 0; x < 16; x++) {
    if (px[((f * 16 + y) * w + x) * 4 + 3] > 0) opaque++;
  }
  console.log("  帧 " + f + "：不透明像素 " + opaque);
}
