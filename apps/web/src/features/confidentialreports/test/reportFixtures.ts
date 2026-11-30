import type { ConfidentialReport, DraftField, DraftWrittenPart } from "../api/types";

/** A fictional finance chief's draft, as the server answers it; nobody here exists. */
export function aDraftedReport(overrides: Partial<ConfidentialReport> = {}): ConfidentialReport {
  const field = (key: DraftField["key"], value: string | null, source: DraftField["source"]): DraftField => ({
    key,
    value,
    source,
    from: null,
    evidence: [],
    alternatives: [],
    settled: true,
  });
  return {
    status: "review",
    failure: null,
    template: "standard",
    templateId: null,
    templateName: null,
    cvVersionId: "cv-v1",
    version: 3,
    documentId: null,
    attachments: [],
    updatedAt: "2026-11-28T10:00:00Z",
    expiresAt: null,
    draft: {
      fields: [
        field("positionTitle", "Chief Financial Officer", "position"),
        field("client", "Group Finance", "position"),
        field("candidateName", "Margot Ellery", "record"),
        {
          ...field("currentRole", "Group Finance Director, Harbourline Holdings", "cv"),
          from: "CV",
          evidence: [{ from: "CV", quote: "Group Finance Director, 2019 – Present" }],
        },
        field("location", "Dubai, United Arab Emirates", "record"),
        field("nationality", null, "none"),
        field("contact", "margot.ellery@mail.example · +971 50 123 4567", "record"),
        field("languages", "English · French", "record"),
        {
          key: "noticePeriod",
          value: null,
          source: "none",
          from: null,
          evidence: [],
          alternatives: [
            { source: "record", from: "Record", value: "3 months", quote: null },
            {
              source: "call",
              from: "Call · 14 Nov 2026, 12:40",
              value: "2 months, negotiable",
              quote: "They'd let me go after two.",
            },
          ],
          settled: false,
        },
        field("availableFrom", "Jan 2027", "record"),
        field("mobility", "Open within the region", "record"),
        field("summary", "Group Finance Director since 2019.", "assessment"),
        field("brings", "Treasury depth.", "ai"),
        field("workingStyle", null, "none"),
        field("motivation", "Wants a seat where finance shapes the strategy.", "call"),
      ],
      career: [
        {
          title: "Harbourline Holdings",
          text: "Group Finance Director · 2019 – Present",
          source: "cv",
          evidence: [],
          written: [],
        },
      ],
      education: [{ title: "University of Leeds", text: "BSc Accounting · 2004 – 2007", source: "cv", evidence: [], written: [] }],
      training: [],
      notices: ["assessmentDraft"],
      unsettled: 1,
      empty: 2,
      attachments: [],
      written: [],
    },
    ...overrides,
  };
}

/** The same draft written for a firm's uploaded template: a part of its own, and one per employer and per role. */
export function anUploadedReport(overrides: Partial<ConfidentialReport> = {}): ConfidentialReport {
  const drafted = aDraftedReport();
  const draft = drafted.draft!;
  const written = (tag: string, label: string, role: number | null, value: string): DraftWrittenPart => ({
    tag,
    label,
    role,
    value,
    source: "ai",
    evidence: [],
  });
  return {
    ...drafted,
    template: "uploaded",
    templateId: "t1",
    templateName: "Board shortlist profile",
    draft: {
      ...draft,
      written: [
        {
          tag: "custom.hobbies",
          label: "Hobbies",
          role: null,
          value: "Sailing",
          source: "ai",
          evidence: [{ from: "Call · 14 Nov 2026", quote: "I sail most weekends." }],
        },
      ],
      career: [
        {
          title: "Harbourline Holdings",
          text: "Group Finance Director · 2019 – Present\nFinance Director · 2015 – 2019",
          source: "cv",
          evidence: [],
          written: [
            written("customCompanyNote", "About the company", null, "A Gulf holding group"),
            written("customReasonForLeaving", "Reason for leaving", 0, "Still there"),
            written("customReasonForLeaving", "Reason for leaving", 1, "Promoted"),
          ],
        },
      ],
    },
    ...overrides,
  };
}
