import { describe, expect, it } from "vitest";
import type { PersonRecord } from "../api/types";
import { COPY_NEEDS_FIRM_DETAILS, emailCopyBlockOf } from "./consentChoice";

const recordWith = (overrides: Partial<Pick<PersonRecord, "doNotContact" | "processingRestriction">> & {
  emails?: number;
}) =>
  ({
    contacts: { emails: Array.from({ length: overrides.emails ?? 1 }, () => ({ address: "noor@example.com" })) },
    doNotContact: overrides.doNotContact ?? null,
    processingRestriction: overrides.processingRestriction ?? null,
  }) as unknown as PersonRecord;

describe("emailCopyBlockOf", () => {
  it("lets a copy go only with the firm's details set and a reachable address", () => {
    expect(emailCopyBlockOf(recordWith({}), true)).toBeNull();
    expect(emailCopyBlockOf(recordWith({}), false)).toBe(COPY_NEEDS_FIRM_DETAILS);
    expect(emailCopyBlockOf(recordWith({ emails: 0 }), true)).toBe("No email on file");
    expect(
      emailCopyBlockOf(recordWith({ doNotContact: {} as PersonRecord["doNotContact"] }), true),
    ).toBe("Do not contact is set");
    expect(
      emailCopyBlockOf(recordWith({ processingRestriction: {} as PersonRecord["processingRestriction"] }), true),
    ).toBe("Processing restricted");
  });
});
