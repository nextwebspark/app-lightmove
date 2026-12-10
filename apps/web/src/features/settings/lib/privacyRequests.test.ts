import { describe, expect, it } from "vitest";
import type { PrivacyRequest } from "../api/privacyRequestsApi";
import { daysBetween, dueOf, howLine, openSummary, pressingFlag } from "./privacyRequests";

const TODAY = "2026-12-10";

function request(overrides: Partial<PrivacyRequest> = {}): PrivacyRequest {
  return {
    id: "r1",
    personId: "p1",
    personName: "Lina Farouk",
    right: "copy",
    source: "privacy_page",
    loggedByName: null,
    reference: null,
    receivedOn: "2026-11-08",
    dueOn: "2026-12-08",
    ...overrides,
  };
}

describe("privacy requests", () => {
  it("counts whole days between two dates", () => {
    expect(daysBetween("2026-12-10", "2026-12-13")).toBe(3);
    expect(daysBetween("2026-12-10", "2026-12-08")).toBe(-2);
  });

  it("goes amber within the week the admins are reminded in, the due day included, and red once it has passed", () => {
    expect(dueOf({ dueOn: "2026-12-08" }, TODAY)).toEqual({ label: "Overdue by 2 days", tone: "overdue" });
    expect(dueOf({ dueOn: "2026-12-09" }, TODAY)).toEqual({ label: "Overdue by 1 day", tone: "overdue" });
    expect(dueOf({ dueOn: TODAY }, TODAY)).toEqual({ label: "Due today", tone: "soon" });
    expect(dueOf({ dueOn: "2026-12-17" }, TODAY)).toEqual({ label: "Due in 7 days", tone: "soon" });
    expect(dueOf({ dueOn: "2026-12-18" }, TODAY).tone).toBe("later");
  });

  it("says where a request came from, when, and the firm's own reference", () => {
    expect(howLine(request())).toMatch(/^From their privacy page · received /);
    const logged = howLine(request({ source: "logged", loggedByName: "Yasmin Haddad", reference: "DSR-14" }));
    expect(logged).toMatch(/^Logged by Yasmin Haddad · received .+ · DSR-14$/);
  });

  it("summarises the open ones and flags what is pressing", () => {
    expect(openSummary([])).toBe("No open requests.");
    expect(openSummary([request(), request({ id: "r2" })])).toMatch(/^2 open · the next is due /);

    expect(pressingFlag([], TODAY)).toBeNull();
    expect(pressingFlag([request({ dueOn: "2027-01-01" })], TODAY)).toBeNull();
    expect(pressingFlag([request({ dueOn: "2026-12-13" })], TODAY)).toEqual({ label: "1 due this week", tone: "soon" });
    expect(pressingFlag([request(), request({ id: "r2", dueOn: "2026-12-13" })], TODAY)).toEqual({
      label: "1 overdue",
      tone: "overdue",
    });
  });
});
