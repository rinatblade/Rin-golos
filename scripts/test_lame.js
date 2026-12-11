// Проверка кодека lamejs перед сборкой APK: кодируем 2 секунды стерео-синуса в MP3.
const vm = require('vm');
const fs = require('fs');

const code = fs.readFileSync('app/src/main/assets/lame.min.js', 'utf8');
const ctx = { console };
vm.createContext(ctx);
vm.runInContext(code, ctx);
const lj = vm.runInContext('typeof lamejs !== "undefined" ? lamejs : undefined', ctx);
if (!lj || !lj.Mp3Encoder) {
  console.error('lamejs.Mp3Encoder не найден в lame.min.js');
  process.exit(1);
}
const rate = 44100;
const n = rate * 2;
const L = new Int16Array(n);
const R = new Int16Array(n);
for (let i = 0; i < n; i++) {
  L[i] = Math.round(12000 * Math.sin(2 * Math.PI * 440 * i / rate));
  R[i] = Math.round(12000 * Math.sin(2 * Math.PI * 660 * i / rate));
}
const enc = new lj.Mp3Encoder(2, rate, 320);
let total = 0;
let first = null;
for (let p = 0; p < n; p += 1152) {
  const e = Math.min(p + 1152, n);
  const b = enc.encodeBuffer(L.subarray(p, e), R.subarray(p, e));
  if (b.length > 0) {
    if (!first) first = b;
    total += b.length;
  }
}
const f = enc.flush();
total += f.length;
console.log('mp3 bytes:', total, 'first bytes:', first ? [first[0] & 255, first[1] & 255] : null);
// 2 секунды при 192 кбит/с ~ 48000 байт
if (total < 70000 || total > 100000 || !first || (first[0] & 255) !== 0xFF) {
  console.error('Неожиданный результат кодирования');
  process.exit(1);
}
console.log('OK');
