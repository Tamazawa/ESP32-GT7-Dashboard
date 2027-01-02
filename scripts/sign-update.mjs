// Writes the signed list of files for updates over Wi-Fi:
//   node scripts/sign-update.mjs <private-key.pem> [folder = installer]
// Run it after the firmware and the APK are final. The private key must never be in this repository.
import { createHash, createPrivateKey, createPublicKey, sign, verify } from "node:crypto";
import { existsSync, readFileSync, writeFileSync } from "node:fs";

const [keyPath, folder = "installer"] = process.argv.slice(2);
if (!keyPath) throw new Error("Usage: node scripts/sign-update.mjs <private-key.pem> [folder]");
const boards = ["2432s024", "ili9341", "st7789", "2432s032", "3248s035", "8048s043", "8048s050", "8048s070"];
const firmware = folder === "installer" ? "installer/firmware" : folder;
const files = boards.map((board) => [board, `${firmware}/firmware-${board}.bin`]);
files.push(["android", folder === "installer" ? "android/GT7-Dashboard.apk" : `${folder}/GT7-Dashboard.apk`]);
const version = readFileSync(existsSync(`${folder}/VERSION`) ? `${folder}/VERSION` : "VERSION", "utf8").trim();
let text = `GT7-OTA 1\nversion ${version}\n`;
for (const [name, path] of files) {
  if (folder !== "installer" && !existsSync(path)) continue; // a test may cover a few boards only
  const data = readFileSync(path);
  if (name !== "android" && !data.includes(Buffer.from(`${version}\0`))) throw new Error(`${path} is not version ${version}`);
  text += `${name} ${data.length} ${createHash("sha256").update(data).digest("hex")} ${path}\n`;
}
const key = createPrivateKey(readFileSync(keyPath));
const signature = sign("sha256", Buffer.from(text), key);
// The firmware only accepts its own key, so a wrong one must fail here and not on the boards.
const source = readFileSync("src/OtaUpdate.h", "utf8");
const pem = [...source.matchAll(/^ {4}"(.*)\\n"/gm)].map((m) => m[1]).join("\n");
if (!verify("sha256", Buffer.from(text), createPublicKey(pem), signature)) throw new Error("This key does not belong to the firmware");
writeFileSync(`${folder}/ota.txt`, `${text}sig ${signature.toString("hex")}\n`);
console.log(`${folder}/ota.txt: version ${version}, ${text.split("\n").length - 3} files`);
