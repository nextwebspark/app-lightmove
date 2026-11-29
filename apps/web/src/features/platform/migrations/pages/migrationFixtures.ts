import type { Migration } from "../api/types";

/** M-0012, Meridian's Bullhorn backup: the cast every migration screen and test shares. */
export const migration = (overrides: Partial<Migration> = {}): Migration => ({
  id: "m12",
  ref: "M-0012",
  firmWorkspaceId: "ws1",
  firmName: "Meridian Search Partners",
  sandboxWorkspaceId: "ws2",
  sandboxName: "Meridian Search Partners (sandbox)",
  source: "BULLHORN",
  label: "Full backup, Nov 2026",
  createdByName: "Noor Rahman",
  createdAt: "2026-11-26T09:00:00Z",
  bundleState: "PASSED",
  bundleFileName: "meridian-bullhorn-2026-11-01.zip",
  bundleSizeBytes: 1932735283,
  uploadedByName: "Noor Rahman",
  uploadedAt: "2026-11-26T11:20:00Z",
  checkedAt: "2026-11-26T11:31:00Z",
  report: {
    source: "BULLHORN",
    recordCounts: { user: 24, person: 18233, note: 402117, document: 52408 },
    problems: [],
    problemCount: 0,
  },
  lastStepByName: "Noor Rahman",
  lastStepAt: "2026-11-26T11:31:00Z",
  ...overrides,
});
