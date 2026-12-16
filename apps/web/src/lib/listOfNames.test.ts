import { describe, expect, it } from "vitest";
import { listOfNames } from "./listOfNames";

describe("listOfNames", () => {
  it("names a list as a sentence would", () => {
    expect(listOfNames([])).toBe("");
    expect(listOfNames(["Alpha"])).toBe("Alpha");
    expect(listOfNames(["Alpha", "Beta"])).toBe("Alpha and Beta");
    expect(listOfNames(["Alpha", "Beta", "Gamma"])).toBe("Alpha, Beta and Gamma");
    expect(listOfNames(["Google", "LinkedIn"], "or")).toBe("Google or LinkedIn");
  });
});
