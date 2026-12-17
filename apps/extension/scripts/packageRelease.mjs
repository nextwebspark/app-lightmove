/**
 * Builds a publishable extension and zips it for the Chrome Web Store.
 *
 * Three things fail silently when this is done by hand: a build with no LM_WORKSPACE_ORIGIN bakes in a
 * placeholder host, a `key` left in the uploaded manifest, and zipping the folder rather than its
 * contents. Each is handled below.
 */
import { execFileSync } from "node:child_process";
import { readdirSync, readFileSync, writeFileSync, rmSync, mkdirSync, cpSync } from "node:fs";
import { resolve } from "node:path";

const workspaceOrigin = process.env.LM_WORKSPACE_ORIGIN?.trim();
if (!workspaceOrigin) {
  console.error(
    "\n\x1b[31m  ✗ LM_WORKSPACE_ORIGIN is not set.\x1b[0m\n" +
      "    A release must name the workspace it talks to — the manifest asks Chrome for permission on\n" +
      "    that exact host, and it cannot be changed after the fact.\n\n" +
      "    LM_WORKSPACE_ORIGIN=https://your-service.run.app npm run build:release\n",
  );
  process.exit(1);
}

const releaseOrigin = new URL(workspaceOrigin);
if (releaseOrigin.protocol !== "https:" || ["localhost", "127.0.0.1", "[::1]"].includes(releaseOrigin.hostname)) {
  console.error(`\n\x1b[31m  ✗ A release must point at a deployed https origin, not "${workspaceOrigin}".\x1b[0m\n`);
  process.exit(1);
}

const run = (command, args, cwd) =>
  execFileSync(command, args, {
    stdio: "inherit",
    cwd,
    env: { ...process.env, LM_WORKSPACE_ORIGIN: workspaceOrigin },
  });

// Anchored on this script, never the cwd: npm chooses the working directory for a run script, and
// this one both deletes a tree and writes a zip. The build is anchored for the same reason — run from
// elsewhere it would build a different workspace, or none, and zip whatever dist/ happened to hold.
const extensionDir = resolve(import.meta.dirname, "..");

run("npm", ["run", "build"], extensionDir);

// Packaged from a copy, so dist/ keeps its `key` and stays loadable unpacked after a release build.
const packageDir = resolve(extensionDir, "release/package");
rmSync(resolve(extensionDir, "release"), { recursive: true, force: true });
mkdirSync(packageDir, { recursive: true });
cpSync(resolve(extensionDir, "dist"), packageDir, { recursive: true });

const manifestPath = resolve(packageDir, "manifest.json");
const manifest = JSON.parse(readFileSync(manifestPath, "utf8"));
delete manifest.key;
writeFileSync(manifestPath, JSON.stringify(manifest, null, 2));

// Source maps are for debugging our own build, not for the listing — and they carry the full original
// sources, which there is no reason to ship. Every one of them, including the chunks'.
// readdirSync's recursive option, not fs.globSync: that landed in Node 22 and the repo's engines
// field allows 20, so a maintainer running this by hand would lose a full build to it.
for (const map of readdirSync(packageDir, { recursive: true }).filter((file) => String(file).endsWith(".map"))) {
  rmSync(resolve(packageDir, map), { force: true });
}

const EXPECTED_PERMISSIONS = ["offscreen", "scripting", "sidePanel", "storage"];
const grantedPermissions = [...(manifest.permissions ?? [])].sort();
if (JSON.stringify(grantedPermissions) !== JSON.stringify(EXPECTED_PERMISSIONS) || "key" in manifest) {
  console.error(
    `\n\x1b[31m  ✗ The manifest asks for [${grantedPermissions}], not [${EXPECTED_PERMISSIONS}]` +
      " (or still carries a key). Update the store justifications before changing this list.\x1b[0m\n",
  );
  process.exit(1);
}

const zipPath = resolve(extensionDir, `release/uncava-capture-${manifest.version}.zip`);
run("zip", ["-qr", zipPath, ".", "-x", ".*", "*/.*"], packageDir);

console.log(
  `\n\x1b[32m  ✓ ${zipPath}\x1b[0m\n` +
    `    Built against ${workspaceOrigin}\n\n` +
    "    Upload it at https://chrome.google.com/webstore/devconsole. The first upload assigns the\n" +
    "    store id: set it as EXTENSION_ID and redeploy once the review approves (web-store.md §3, §8),\n" +
    "    or the API refuses the extension by CORS and the pairing page cannot find it.\n",
);
