import { describe, expect, it } from "vitest";
import {
  aReportTemplate,
  aTemplateLeftover,
  aTemplatePart,
  aTemplateRepeat,
  aTemplateSummary,
} from "../test/templateFixtures";
import {
  AI_WRITES,
  bandsAreValid,
  changeFor,
  DEFAULT_INSTRUCTION,
  equalBandsOf,
  fieldGroupsFor,
  filledWithOf,
  KEPT_AS_IS,
  LEFT_OUT,
  levelsAreValid,
  publishBlockedBy,
  repeatLineOf,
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

  it("offers a picture only pictures, any other part no picture, and a repeat's fields only inside it", () => {
    const template = aReportTemplate();
    const keysOf = (part: Parameters<typeof aTemplatePart>[0]) =>
      fieldGroupsFor(aTemplatePart(part), template.fields).flatMap((group) => group.fields.map((f) => f.key));

    expect(keysOf({ kind: "static", picture: true })).toEqual(["firm.logo"]);
    expect(keysOf({})).not.toContain("firm.logo");
    expect(keysOf({})).not.toContain("career.employers");
    expect(keysOf({})).not.toContain("career.employers.name");
    expect(keysOf({ within: ["career.employers"] })).toContain("career.employers.name");
  });

  it("keeps a written part's missing instruction missing when only its empty value changes", () => {
    const part = aTemplatePart({ kind: "narrative", field: "custom", label: "Reason", instruction: null });

    expect(changeFor(aReportTemplate(), part, AI_WRITES, { ifEmpty: "blank" })).toMatchObject({
      instruction: null,
      ifEmpty: "blank",
    });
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
    expect(publishBlockedBy(aReportTemplate({ unconfirmed: 1, leftovers: [aTemplateLeftover()] }))).toBe(
      "Keep or remove the 1 line left from the template to publish",
    );
    expect(
      publishBlockedBy(
        aReportTemplate({ unconfirmed: 1, leftovers: [aTemplateLeftover(), aTemplateLeftover({ decision: "keep" })] }),
      ),
    ).toBe("Keep or remove the 1 line left from the template to publish");
  });

  it("leaves a part out of the report with nothing to fill it", () => {
    const part = aTemplatePart({ kind: "unsupported", field: null });

    expect(changeFor(aReportTemplate(), part, LEFT_OUT)).toEqual({
      version: 4,
      kind: "removed",
      field: null,
      label: null,
      instruction: null,
      ifEmpty: "hide",
    });
    expect(filledWithOf(aTemplatePart({ kind: "removed", field: null }))).toBe(LEFT_OUT);
  });

  it("says what becomes of a repeat's further examples, and of a block nothing fills", () => {
    expect(repeatLineOf(aTemplateRepeat())).toBeNull();
    expect(repeatLineOf(aTemplateRepeat({ examples: 1, keepExamples: true }))).toBe(
      "1 more example block follows the first, and each report keeps it.",
    );
    expect(repeatLineOf(aTemplateRepeat({ filled: false, examples: 2 }))).toMatch(/^Nothing inside is filled yet/);
  });

  it("asks for named levels, every one where a report writes the name", () => {
    expect(levelsAreValid(["Low", "", "High"], "columnMark")).toBe(true);
    expect(levelsAreValid(["", "", ""], "bar")).toBe(false);
    expect(levelsAreValid(["Low", "", "High"], "word")).toBe(false);
    expect(levelsAreValid(["Low", "x".repeat(61)], "bar")).toBe(false);
  });
});
