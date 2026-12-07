import { describe, expect, it } from "vitest";
import { providerLabel } from "./accountDeletion";

describe("accountDeletion", () => {
  it("labels a provider by its own name, and one it does not know by its id", () => {
    expect(providerLabel("google")).toBe("Google");
    expect(providerLabel("linkedin")).toBe("LinkedIn");
    expect(providerLabel("okta")).toBe("Okta");
  });
});
