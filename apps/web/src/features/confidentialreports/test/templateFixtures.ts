import type {
  ReportTemplate,
  ReportTemplateSummary,
  TemplateField,
  TemplateLeftover,
  TemplatePart,
  TemplateRating,
  TemplateRepeat,
} from "../api/types";

export const TEMPLATE_FIELDS: TemplateField[] = [
  { key: "firm.logo", label: "Firm logo", shape: "image", repeat: null, sensitive: false },
  { key: "firm.name", label: "Firm name", shape: "text", repeat: null, sensitive: false },
  { key: "position.client", label: "Client", shape: "text", repeat: null, sensitive: false },
  { key: "consultant.name", label: "Consultant's name", shape: "text", repeat: null, sensitive: false },
  { key: "candidate.name", label: "Candidate's name", shape: "text", repeat: null, sensitive: false },
  { key: "candidate.location", label: "Location", shape: "text", repeat: null, sensitive: false },
  { key: "candidate.languages", label: "Languages", shape: "text", repeat: null, sensitive: false },
  { key: "candidate.age", label: "Age or year of birth", shape: "text", repeat: null, sensitive: true },
  { key: "package.current.total", label: "Current package, total", shape: "text", repeat: null, sensitive: false },
  { key: "career.employers", label: "Career, each employer", shape: "repeat", repeat: null, sensitive: false },
  { key: "career.employers.name", label: "Employer", shape: "text", repeat: "career.employers", sensitive: false },
  {
    key: "career.employers.latestTitle",
    label: "Latest title at the employer",
    shape: "text",
    repeat: "career.employers",
    sensitive: false,
  },
  { key: "evaluation.summary", label: "Summary", shape: "prose", repeat: null, sensitive: false },
  { key: "evaluation.brings", label: "What they bring", shape: "list", repeat: null, sensitive: false },
  { key: "evaluation.motivation", label: "Motivation", shape: "prose", repeat: null, sensitive: false },
  { key: "custom", label: "Written by the AI to an instruction", shape: "prose", repeat: null, sensitive: false },
];

export function aTemplatePart(overrides: Partial<TemplatePart> = {}): TemplatePart {
  return {
    id: "part-1",
    asks: "Location",
    kind: "value",
    field: "candidate.location",
    fieldLabel: "Location",
    label: null,
    instruction: null,
    ifEmpty: "hide",
    guidance: false,
    sensitive: false,
    within: [],
    picture: false,
    flagged: false,
    confirmed: false,
    ...overrides,
  };
}

export function aTemplateRating(overrides: Partial<TemplateRating> = {}): TemplateRating {
  return {
    levels: ["Low", "", "", "", "High"],
    style: "columnMark",
    bands: [2, 4, 6, 8],
    examples: true,
    rows: ["Strategic thinking", "Leadership", "Communication"],
    flagged: true,
    confirmed: false,
    ...overrides,
  };
}

export function aTemplateRepeat(overrides: Partial<TemplateRepeat> = {}): TemplateRepeat {
  return {
    id: "repeat-1",
    field: "career.employers",
    fieldLabel: "Career, each employer",
    rows: true,
    examples: 0,
    keepExamples: false,
    filled: true,
    flagged: false,
    confirmed: false,
    ...overrides,
  };
}

export function aTemplateLeftover(overrides: Partial<TemplateLeftover> = {}): TemplateLeftover {
  return {
    paragraph: "d.p17",
    section: "CANDIDATE REPORT",
    text: "A summary of Name of Candidate for Company Name.",
    reason: "placeholder",
    decision: null,
    ...overrides,
  };
}

export function aReportTemplate(overrides: Partial<ReportTemplate> = {}): ReportTemplate {
  return {
    id: "t1",
    name: "Board shortlist profile",
    status: "draft",
    language: "en",
    isDefault: false,
    version: 4,
    versionNo: 1,
    fileName: "Board_profile.docx",
    readStatus: "read",
    readFailure: null,
    hint: null,
    taggedByHand: false,
    standardTags: false,
    fontWarnings: [],
    defaultAttachments: ["cv"],
    filled: 6,
    unconfirmed: 2,
    sections: [
      {
        title: "CANDIDATE REPORT",
        parts: [
          aTemplatePart({ id: "part-1", asks: "Name", field: "candidate.name", fieldLabel: "Candidate's name" }),
          aTemplatePart({
            id: "part-2",
            asks: "Born",
            field: "candidate.age",
            fieldLabel: "Age or year of birth",
            ifEmpty: "notDisclosed",
            sensitive: true,
          }),
          aTemplatePart({
            id: "part-3",
            asks: "Current package",
            field: "package.current.total",
            fieldLabel: "Current package, total",
            flagged: true,
          }),
        ],
        repeats: [],
        choices: [],
      },
      {
        title: "CAREER",
        parts: [
          aTemplatePart({
            id: "part-4",
            asks: "Company",
            field: "career.employers.name",
            fieldLabel: "Employer",
            within: ["career.employers"],
          }),
        ],
        repeats: [aTemplateRepeat()],
        choices: [],
      },
      {
        title: "MOTIVATION",
        parts: [
          aTemplatePart({
            id: "part-5",
            asks: "Hobbies",
            kind: "narrative",
            field: "custom",
            fieldLabel: "Written by the AI to an instruction",
            label: "Hobbies",
            instruction: "The candidate's hobbies, in a few words.",
            flagged: true,
          }),
          aTemplatePart({ id: "part-6", asks: "a shape on page 4", kind: "unsupported", field: null, fieldLabel: null }),
        ],
        repeats: [],
        choices: [{ id: "choice-1", options: ["Additional information", "Hobbies"], keep: 0, flagged: false, confirmed: true }],
      },
    ],
    rating: aTemplateRating({ flagged: false, confirmed: true }),
    leftovers: [],
    fields: TEMPLATE_FIELDS,
    updatedAt: "2026-11-29T10:00:00Z",
    ...overrides,
  };
}

export function aTemplateSummary(overrides: Partial<ReportTemplateSummary> = {}): ReportTemplateSummary {
  return {
    id: "t1",
    name: "Board shortlist profile",
    status: "draft",
    language: "en",
    isDefault: false,
    readStatus: "read",
    readFailure: null,
    filled: 6,
    unconfirmed: 2,
    fileName: "Board_profile.docx",
    createdAt: "2026-11-28T10:00:00Z",
    updatedAt: "2026-11-29T10:00:00Z",
    ...overrides,
  };
}
