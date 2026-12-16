import { describe, expect, it } from "vitest";
import { aTemplateSummary } from "../test/templateFixtures";
import { initialTemplateOf, startPayloadOf, STANDARD_KEY, templateOptionsOf } from "./templatePicker";

describe("templatePicker", () => {
  const ready = aTemplateSummary({ id: "t1", status: "ready", isDefault: true });
  const draft = aTemplateSummary({ id: "t2", status: "draft", isDefault: false });

  it("offers Standard first, as the default only while no published template is", () => {
    expect(templateOptionsOf([draft]).map((option) => [option.key, option.isDefault, option.ready])).toEqual([
      [STANDARD_KEY, true, true],
      ["t2", false, false],
    ]);
    expect(templateOptionsOf([ready])[0].isDefault).toBe(false);
  });

  it("opens on the template asked for while it is published, else the default, else another than the one left", () => {
    const options = templateOptionsOf([ready, draft]);

    expect(initialTemplateOf(options, { prefer: STANDARD_KEY })).toBe(STANDARD_KEY);
    expect(initialTemplateOf(options, { prefer: "t2" })).toBe("t1");
    expect(initialTemplateOf(options, { avoid: "t1" })).toBe(STANDARD_KEY);
    expect(initialTemplateOf(options, undefined)).toBe("t1");
  });

  it("names Standard by kind and an uploaded template by its id", () => {
    expect(startPayloadOf(STANDARD_KEY, null)).toEqual({ template: "standard", cvVersionId: null });
    expect(startPayloadOf("t1", "cv-v2")).toEqual({ templateId: "t1", cvVersionId: "cv-v2" });
  });
});
