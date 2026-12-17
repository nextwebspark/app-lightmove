import { describe, expect, it } from "vitest";
import { buildManifest } from "../manifest.config";

const ORIGIN = "https://beta.uncava.com";

describe("the store manifest", () => {
  const manifest = buildManifest(ORIGIN);

  it("asks for exactly the permissions the store justifications cover", () => {
    expect([...manifest.permissions].sort()).toEqual(["offscreen", "scripting", "sidePanel", "storage"]);
  });

  it("never reads browsing history or every site", () => {
    expect(manifest.permissions).not.toContain("tabs");
    expect(manifest.permissions).not.toContain("activeTab");
    expect(JSON.stringify(manifest)).not.toContain("<all_urls>");
    expect(manifest).not.toHaveProperty("content_scripts");
  });

  it("reaches only the workspace and LinkedIn", () => {
    expect(manifest.host_permissions).toEqual([`${ORIGIN}/*`, "*://*.linkedin.com/*"]);
    expect(manifest.externally_connectable.matches).toEqual([`${ORIGIN}/*`]);
  });

  it("requires a Chrome that has the side panel", () => {
    expect(Number(manifest.minimum_chrome_version)).toBeGreaterThanOrEqual(116);
  });
});
