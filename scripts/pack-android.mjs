// Az Android projekt becsomagolása a webes oldalhoz (fájlböngésző + zip letöltés).
import { execSync } from "node:child_process";
import fs from "node:fs";
import path from "node:path";

const root = path.resolve("snowtrack-android");
const outDir = path.resolve("src/generated");
fs.mkdirSync(outDir, { recursive: true });

const files = [];
function walk(dir) {
  for (const name of fs.readdirSync(dir).sort()) {
    const full = path.join(dir, name);
    const stat = fs.statSync(full);
    if (stat.isDirectory()) {
      walk(full);
    } else if (!name.endsWith(".jar")) {
      files.push({
        path: path.relative(root, full).split(path.sep).join("/"),
        content: fs.readFileSync(full, "utf8"),
      });
    }
  }
}
walk(root);
fs.writeFileSync(path.join(outDir, "projectFiles.json"), JSON.stringify(files));

const zipPath = "/tmp/snowtrack-android.zip";
if (fs.existsSync(zipPath)) fs.unlinkSync(zipPath);
execSync(`zip -r -q ${zipPath} snowtrack-android -x "*/build/*" "*/.gradle/*"`);
const b64 = fs.readFileSync(zipPath).toString("base64");
fs.writeFileSync(
  path.join(outDir, "projectZip.ts"),
  `export const projectZipBase64 = "${b64}";\n`
);
console.log(`Packed ${files.length} text files, zip ${(b64.length * 0.75 / 1024).toFixed(0)} KB`);
