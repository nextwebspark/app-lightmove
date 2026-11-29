import { describe, expect, it } from "vitest";
import { aReportTemplate, aTemplatePart, aTemplateSummary } from "../test/templateFixtures";
import {
  AI_WRITES,
  bandsAreValid,
  changeFor,
  DEFAULT_INSTRUCTION,
  equalBandsOf,
  fieldGroupsFor,
  filledWithOf,
  KEPT_AS_IS,
  publishBlockedBy,
  statusLineOf,
} from "./reportTemplates";

describe("reportTemplates", () => {
  it("picks a part's kind from the field: prose stays where the part is, a list is a list", () => {
    const template = aReportTemplate();
    const value = aTemplatePart({ kind: "value", field: "candidate.location" });
    const narrative = aTemplatePart({ kind: "narrative", field: "evaluation.motivation" });

    expect(changeFor(template, value, "evaluation.summary")).toMatchObject({ kind: "value", field: "evaluation.summary" });
    expect(changeFor(template, narrative, "candidate.location")).toMatchObject({ kind: "narrative" });
    expect(changeFor(template, value, "evaluation.brings")).toMatchObject({ kind: "list" });
  });

  it("gives a part the AI writes a label and an instruction, and one kept as is neither", () => {
    const template = aReportTemplate();
    const part = aTemplatePart({ asks: "Hobbies", label: null, instruction: null });

    expect(changeFor(template, part, AI_WRITES)).toMatchObject({
      kind: "narrative",
      field: "custom",
      label: "Hobbies",
      instruction: DEFAULT_INSTRUCTION,
    });
    expect(changeFor(template, part, KEPT_AS_IS)).toMatchObject({ kind: "static", field: null, instruction: null });
    expect(filledWithOf(aTemplatePart({ kind: "unsupported", field: null }))).toBe(KEPT_AS_IS);
  });

  it("offers a picture part only pictures, and any other part no picture or repeat", () => {
    const template = aReportTemplate();
    const keysOf = (kind: "image" | "value") =>
      fieldGroupsFor(aTemplatePart({ kind }), template.fields).flatMap((group) => group.fields.map((f) => f.key));

    expect(keysOf("image")).toEqual(["firm.logo"]);
    expect(keysOf("value")).not.toContain("firm.logo");
    expect(keysOf("value")).not.toContain("career.employers");
  });

  it("says where a template has got to in the list", () => {
    expect(statusLineOf(aTemplateSummary({ readStatus: "reading" }))).toBe("Board_profile.docx · being read");
    expect(statusLineOf(aTemplateSummary({ status: "draft", unconfirmed: 1 }))).toBe(
      "Board_profile.docx · 1 part needs you",
    );
    expect(statusLineOf(aTemplateSummary({ status: "draft", unconfirmed: 0 }))).toBe(
      "Board_profile.docx · ready to publish",
    );
    expect(statusLineOf(aTemplateSummary({ status: "ready", filled: 31 }))).toBe("Board_profile.docx · 31 parts filled");
  });

  it("holds the score bands in order and below 10, equal by default", () => {
    expect(equalBandsOf(5)).toEqual([2, 4, 6, 8]);
    expect(bandsAreValid([2, 4, 6, 8])).toBe(true);
    expect(bandsAreValid([2, 2, 6, 8])).toBe(false);
    expect(bandsAreValid([2, 4, 6, 10])).toBe(false);
  });

  it("names what holds Publish back", () => {
    expect(publishBlockedBy(aReportTemplate({ unconfirmed: 2 }))).toBe("Confirm the 2 flagged parts to publish");
    expect(publishBlockedBy(aReportTemplate({ readStatus: "reading" }))).toBe(
      "Wait for the reading to finish to publish",
    );
    expect(publishBlockedBy(aReportTemplate({ unconfirmed: 0 }))).toBeNull();
  });
});
