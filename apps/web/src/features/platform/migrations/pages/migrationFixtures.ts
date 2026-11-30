import type { MappingRow, Migration, MigrationMapping } from "../api/types";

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

const mappingRow = (overrides: Partial<MappingRow>): MappingRow => ({
  sourceKey: "",
  label: "",
  count: 0,
  secondCount: 0,
  email: null,
  samples: [],
  target: null,
  targetDetail: null,
  matchedByEmail: false,
  left: false,
  decidedByName: null,
  decidedAt: null,
  ...overrides,
});

/** M-0012's Map step: one status unanswered, one waiting on its reason, a member matched by email. */
export const mappingFixture = (overrides: Partial<MigrationMapping> = {}): MigrationMapping => ({
  fields: [
    mappingRow({ sourceKey: "customText7", label: "customText7", count: 1200, samples: ["Energy", "Utilities"], target: "KEEP" }),
    mappingRow({ sourceKey: "occupation", label: "occupation", count: 18233, samples: ["Chief Financial Officer"], target: "TITLE" }),
  ],
  stages: [
    mappingRow({ sourceKey: "Identified", label: "Identified", count: 1842, target: "identified" }),
    mappingRow({ sourceKey: "Client Interview 2", label: "Client Interview 2", count: 97, left: true }),
    mappingRow({ sourceKey: "Rejected - Client", label: "Rejected - Client", count: 512, target: "clientRejected", left: true }),
  ],
  people: [
    mappingRow({ sourceKey: "u1", label: "Yara Haddad", email: "yara.haddad@meridiansearch.com", count: 41208, secondCount: 3104,
      target: "MEMBER", targetDetail: "user-yara", matchedByEmail: true }),
    mappingRow({ sourceKey: "u2", label: "Leila Mansour", email: "leila.mansour@meridiansearch.com", count: 18402, target: "FORMER_COLLEAGUE" }),
  ],
  tags: [
    mappingRow({ sourceKey: "t1", label: "Board ready", count: 640, target: "EXISTING", targetDetail: "Board ready" }),
    mappingRow({ sourceKey: "t2", label: "2019 energy list", count: 412, target: "SKIP" }),
  ],
  stageOptions: [
    { key: "identified", label: "Research", statuses: [{ key: "identified", label: "Identified", outOfProcess: false, reasons: [] }] },
    { key: "shortlisted", label: "Shortlist", statuses: [
      { key: "clientRejected", label: "Client rejected", outOfProcess: true,
        reasons: [{ key: "technicalFit", label: "Technical fit" }, { key: "culturalFit", label: "Cultural fit" }] },
      { key: "placed", label: "Placed", outOfProcess: false, reasons: [] },
    ] },
  ],
  memberOptions: [{ userId: "user-yara", name: "Yara Haddad" }, { userId: "user-omar", name: "Omar Said" }],
  tagOptions: ["Board ready", "Passive"],
  fieldsNotShown: 0,
  mapped: 7,
  total: 9,
  left: 2,
  ...overrides,
});
