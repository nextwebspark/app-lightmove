import { zodResolver } from "@hookform/resolvers/zod";
import type { Resolver } from "react-hook-form";
import { z } from "zod";
import { formatNumber } from "../../../lib/format";
import { optionalNumber, optionalWebAddress, optionalWholeNumber } from "../../../lib/formFields";
import {
  allowanceTotalOf,
  annualBaseOf,
  bonusAmountOf,
  bonusBasisOf,
  bonusPercentOf,
  incentiveTypesFor,
} from "./compensation";
import { CANDIDATE_MOBILITIES } from "./candidateVocabulary";
import type {
  Candidate,
  CandidateContacts,
  CandidateEmail,
  CandidatePhone,
  CandidateSeniority,
  CandidateStatus,
  ContactEntryInput,
  LongTermIncentiveType,
  PersonBackground,
  SaveCandidatePayload,
} from "../api/types";
import { NOTE_MAX_STORED } from "../../tasks/lib/mentions";
import { candidatesWording } from "../wording";

const EMAIL_SHAPE = /^[^\s@]+@[^\s@]+\.[^\s@]+$/;

/** The server's `MAX_CONTACTS_PER_CHANNEL`. */
export const CONTACTS_PER_CHANNEL = 10;

/** The server's `CandidateProfile.MOST_CAREER_POSTS` and `MOST_LANGUAGES`: what one profile save accepts. */
export const CAREER_POSTS_PER_PROFILE = 25;
export const LANGUAGES_PER_PROFILE = 20;

/** The server's `MoveExpectations.LONGEST_NOTE` and `LONGEST_AVAILABLE_FROM`. */
export const EXPECTATION_NOTE_LENGTH = 200;
export const AVAILABLE_FROM_LENGTH = 60;

/** What one email or phone line holds while it is being edited. `source` rides along, read-only. */
export const contactEntrySchema = z.object({
  value: z.string().trim().max(320),
  kind: z.enum(["", "work", "personal"]),
  verified: z.boolean(),
  primary: z.boolean(),
  source: z.string().nullable(),
});

export type ContactEntryForm = z.input<typeof contactEntrySchema>;

/** The identity two spellings of one contact share, as the server keys the ledger. */
export function contactKeyOf(channel: "email" | "phone", value: string): string {
  const trimmed = value.trim();
  return channel === "phone" ? trimmed.replace(/\D/g, "") : trimmed.toLowerCase();
}

/**
 * A channel's lines. Blank lines are allowed and dropped on save; a line that holds something must
 * be an address (for email), and no two lines may be one contact spelled twice — the second is
 * marked, because silently merging it would hide a slip.
 */
export function contactEntries(channel: "email" | "phone") {
  return z
    .array(contactEntrySchema)
    .max(CONTACTS_PER_CHANNEL, {
      // Read when the form checks, never at import: the schema is built once, and a published edit must reach it.
      error: () =>
        channel === "email"
          ? candidatesWording.text("candidateForm.tenEmailAddressesIsThe")
          : candidatesWording.text("candidateForm.tenPhoneNumbersIsThe"),
    })
    .superRefine((entries, context) => {
      const seen = new Set<string>();
      entries.forEach((entry, index) => {
        const key = contactKeyOf(channel, entry.value);
        if (!key) return;
        if (channel === "email" && !EMAIL_SHAPE.test(entry.value.trim())) {
          context.addIssue({
            code: "custom",
            path: [index, "value"],
            message: candidatesWording.text("candidateForm.thatDoesntLookLikeA"),
          });
          return;
        }
        if (seen.has(key)) {
          context.addIssue({
            code: "custom",
            path: [index, "value"],
            message:
              channel === "email"
                ? candidatesWording.text("candidateForm.thisEmailIsAlreadyListed")
                : candidatesWording.text("candidateForm.thisPhoneIsAlreadyListed"),
          });
        }
        seen.add(key);
      });
    });
}

/** A channel's lines as the request states them: blanks dropped, kind, verified and primary as claimed. */
export function contactInputsOf(entries: ContactEntryForm[]): ContactEntryInput[] {
  return entries
    .filter((entry) => entry.value.trim() !== "")
    .map((entry) => ({
      value: entry.value.trim(),
      kind: entry.kind === "" ? null : entry.kind,
      verified: entry.verified,
      primary: entry.primary,
    }));
}

/** Only a chosen primary is carried as one, so a save never turns the first line standing in into a choice. */
export function contactLineOf(entry: CandidateEmail | CandidatePhone): ContactEntryForm {
  return {
    value: "address" in entry ? entry.address : entry.number,
    kind: entry.kind ?? "",
    verified: entry.verified,
    primary: entry.primary ?? false,
    source: entry.source,
  };
}

export const EMPTY_CONTACT_LINE: ContactEntryForm = {
  value: "",
  kind: "",
  verified: false,
  primary: false,
  source: null,
};

/** The Contact section's save with `value` made its channel's primary — the read view's one-click Make primary. */
export function contactsWithPrimary(contacts: CandidateContacts, channel: "email" | "phone", value: string) {
  const lines = (entries: (CandidateEmail | CandidatePhone)[], wanted: boolean) =>
    contactInputsOf(entries.map(contactLineOf)).map((line) => ({
      ...line,
      primary: wanted ? line.value === value : line.primary,
    }));
  return {
    emails: lines(contacts.emails, channel === "email"),
    phones: lines(contacts.phones, channel === "phone"),
  };
}

/**
 * The executive profile as a form: one schema, cut into the sections the panel edits one at a time.
 *
 * <p>Only the name is required, matching the server. Research arrives in pieces — a name, a company
 * and a rough title from a conference — and demanding a complete profile would send that name into a
 * spreadsheet, which is what these screens exist to replace.
 */
export const candidateSchema = z.object({
  fullName: z.string().trim().min(1, "A name is required").max(200),
  title: z.string().trim().max(200),
  seniority: z.string(),
  status: z.string(),
  employerName: z.string().trim().max(200),
  emails: contactEntries("email"),
  phones: contactEntries("phone"),
  linkedinUrl: optionalWebAddress("LinkedIn URL"),
  locationCountry: z.string().trim().max(100),
  locationCity: z.string().trim().max(100),
  // The three background choices are the team's record, saved through their own door (#1468), never the profile save.
  // "" is "Not confirmed" / "Not recorded", which the report counts apart from any value — see LocalNational.
  localNational: z.enum(["", "uae_national", "ksa_national", "other_gcc_national", "not_local_national"]),
  // Citizenship, as its country's ISO code.
  nationality: z.string().regex(/^([A-Z]{2})?$/, "Choose a country from the list"),
  gender: z.enum(["", "female", "male", "other"]),
  yearsExperience: optionalWholeNumber("Years of experience", 70),
  summary: z.string().trim().max(4000),
  // The Add form's first note: filed as a note on the person, never read back onto the row. Held to the server's
  // own note limit; a 4000 cap once refused a note the server would have filed.
  note: z.string().trim().max(NOTE_MAX_STORED),
  // Wider than the old 400: enrichment writes this field too, and a form that refuses to save a
  // package because research listed nine languages would block the one section it was opened for.
  languages: z.string().trim().max(1200),
  currency: z.string().trim().max(3),
  baseSalary: money("Base salary"),
  // How the two figures were typed, not what is stored: the patch turns them into the annual base
  // and the bonus amount the server holds.
  baseCadence: z.enum(["annual", "monthly"]),
  bonus: bonusFigure(),
  bonusBasis: z.enum(["percent", "fixed"]),
  allowanceLines: z
    .array(z.object({ label: z.string().trim().max(60), amount: money("Allowance") }))
    .max(12, "A package lists 12 allowances at most"),
  longTermIncentive: money("Long-term incentive"),
  longTermIncentiveTypes: z.array(z.enum(["options", "rsus", "cash", "none"])),
  noticePeriod: z.string().trim().max(100),
  expectedBaseSalary: money("Expected base"),
  expectedTotalPackage: money("Expected total package"),
  expectedPackageNote: textUpTo(EXPECTATION_NOTE_LENGTH),
  availableFrom: textUpTo(AVAILABLE_FROM_LENGTH),
  mobility: z.enum(["", ...CANDIDATE_MOBILITIES.map((option) => option.value)]),
  mobilityNote: textUpTo(EXPECTATION_NOTE_LENGTH),
  career: z
    .array(
      z.object({
        company: z.string().trim().max(200),
        title: z.string().trim().max(200),
        period: z.string().trim().max(60),
        location: z.string().nullable().optional(),
      }),
    )
    .max(CAREER_POSTS_PER_PROFILE, `A career history holds ${CAREER_POSTS_PER_PROFILE} posts at most`),
});

/** A figure typed with the thousands separators the field shows it with — "420,000" is 420000. */
function money(label: string) {
  return z
    .string()
    .transform((value) => value.replace(/[,\s]/g, ""))
    .pipe(optionalWholeNumber(label, Number.MAX_SAFE_INTEGER));
}

function textUpTo(longest: number) {
  return z
    .string()
    .trim()
    .max(longest, { error: () => candidatesWording.text("candidateForm.keepItToCharacters", { longest }) });
}

/** The bonus, which alone may carry a "%": a share of base is shown as "45%". */
function bonusFigure() {
  return z
    .string()
    .transform((value) => value.replace(/[,\s%]/g, ""))
    .pipe(optionalNumber("Bonus", Number.MAX_SAFE_INTEGER));
}

/**
 * A share of base with no base comes to nothing storable, and saving it would drop a bonus that was
 * on file. Refused on the bonus field instead, in every form that edits the package.
 */
export function refineCompensation(
  values: { baseSalary?: number; bonus?: number; bonusBasis?: string },
  context: z.RefinementCtx,
) {
  if (values.bonusBasis === "fixed" && values.bonus !== undefined && !Number.isInteger(values.bonus)) {
    context.addIssue({
      code: "custom",
      path: ["bonus"],
      message: candidatesWording.text("candidateForm.bonusMustBeAWhole"),
    });
  }
  if (values.bonusBasis === "percent" && values.bonus !== undefined && values.baseSalary === undefined) {
    context.addIssue({
      code: "custom",
      path: ["bonus"],
      message: candidatesWording.text("candidateForm.aShareOfBaseNeeds"),
    });
  }
}

/** What the inputs hold: every scalar a string, because that is what a text input gives back. */
export type CandidateForm = z.input<typeof candidateSchema>;

/** What the schema hands back once parsed — the numeric fields coerced, or absent. */
export type ParsedCandidateForm = z.output<typeof candidateSchema>;

/** The three a GCC package is itemised in, offered as headings; a line left without a figure is not saved. */
const DEFAULT_ALLOWANCE_LINES: CandidateForm["allowanceLines"] = [
  { label: "Housing", amount: "" },
  { label: "Transport", amount: "" },
  { label: "Education", amount: "" },
];

export const EMPTY_FORM: CandidateForm = {
  fullName: "",
  title: "",
  seniority: "",
  status: "identified",
  employerName: "",
  emails: [],
  phones: [],
  linkedinUrl: "",
  locationCountry: "",
  locationCity: "",
  localNational: "",
  nationality: "",
  gender: "",
  yearsExperience: "",
  summary: "",
  note: "",
  languages: "",
  currency: "",
  baseSalary: "",
  baseCadence: "annual",
  bonus: "",
  bonusBasis: "percent",
  allowanceLines: DEFAULT_ALLOWANCE_LINES,
  longTermIncentive: "",
  longTermIncentiveTypes: [],
  noticePeriod: "",
  expectedBaseSalary: "",
  expectedTotalPackage: "",
  expectedPackageNote: "",
  availableFrom: "",
  mobility: "",
  mobilityNote: "",
  career: [],
};

/**
 * The profile's sections and the fields each one edits. A section is saved on its own, so this is
 * also the list of what one save may change — everything outside it is replayed from the stored
 * profile untouched. Status is in no section: it has a write of its own, and a section that carried
 * it would let a form opened five minutes ago undo a pill flicked since.
 */
export const SECTION_FIELDS = {
  identity: [
    "fullName",
    "title",
    "employerName",
    "seniority",
    "locationCity",
    "locationCountry",
    "linkedinUrl",
  ],
  summary: ["summary"],
  experience: ["career"],
  compensation: [
    "currency",
    "baseSalary",
    "baseCadence",
    "bonus",
    "bonusBasis",
    "allowanceLines",
    "longTermIncentive",
    "longTermIncentiveTypes",
    "noticePeriod",
    "expectedBaseSalary",
    "expectedTotalPackage",
    "expectedPackageNote",
    "availableFrom",
    "mobility",
    "mobilityNote",
  ],
  background: ["localNational", "nationality", "gender", "yearsExperience", "languages"],
  note: ["note"],
} as const satisfies Record<string, readonly (keyof CandidateForm)[]>;

export type ProfileFormSection = keyof typeof SECTION_FIELDS;

type SectionKey<S extends ProfileFormSection> = (typeof SECTION_FIELDS)[S][number];

/** What one section's form hands back: its own fields, parsed, and nothing else. */
export type SectionValues<S extends ProfileFormSection> = Pick<ParsedCandidateForm, SectionKey<S>>;

/**
 * Validates one section of a form that holds the whole profile. The other fields ride along as the
 * stored values and are neither checked nor returned: a section is saved on what it shows, and a
 * stale figure enrichment wrote into Contact must not be able to block a Compensation save with an
 * error nobody can see. The cast is the one place the picked schema meets the full form type.
 */
export function sectionResolver<S extends ProfileFormSection>(
  section: S,
): Resolver<CandidateForm, unknown, SectionValues<S>> {
  const mask = Object.fromEntries(SECTION_FIELDS[section].map((key) => [key, true])) as {
    [K in keyof CandidateForm]?: true;
  };
  const picked = candidateSchema.pick(mask);
  const schema = section === "compensation" ? picked.superRefine(refineCompensation) : picked;
  return zodResolver(schema) as unknown as Resolver<
    CandidateForm,
    unknown,
    SectionValues<S>
  >;
}

/**
 * The stored profile, back in the shapes the inputs hold: strings, and a comma-joined language list. Background is
 * not on the profile a client reads, so it comes from its own read where the caller has one.
 */
export function formOf(candidate: Candidate, background?: PersonBackground | null): CandidateForm {
  return {
    fullName: candidate.fullName,
    title: candidate.title ?? "",
    seniority: candidate.seniority ?? "",
    status: candidate.status,
    employerName: candidate.companyName ?? "",
    emails: candidate.contacts.emails.map(contactLineOf),
    phones: candidate.contacts.phones.map(contactLineOf),
    linkedinUrl: candidate.linkedinUrl ?? "",
    locationCountry: candidate.locationCountry ?? "",
    locationCity: candidate.locationCity ?? "",
    localNational: background?.localNational ?? "",
    nationality: background?.nationality ?? "",
    gender: background?.gender ?? "",
    yearsExperience: candidate.yearsExperience?.toString() ?? "",
    summary: candidate.summary ?? "",
    note: "",
    languages: candidate.languages.slice(0, LANGUAGES_PER_PROFILE).join(", "),
    currency: candidate.compensation.currency ?? "",
    ...compensationFormOf(candidate),
    longTermIncentive: amountOf(candidate.compensation.longTermIncentive),
    longTermIncentiveTypes: [...candidate.compensation.longTermIncentiveTypes],
    noticePeriod: candidate.compensation.noticePeriod ?? "",
    expectedBaseSalary: amountOf(candidate.compensation.expectations?.expectedBaseSalary ?? null),
    expectedTotalPackage: amountOf(candidate.compensation.expectations?.expectedTotalPackage ?? null),
    expectedPackageNote: candidate.compensation.expectations?.expectedPackageNote ?? "",
    availableFrom: candidate.compensation.expectations?.availableFrom ?? "",
    mobility: candidate.compensation.expectations?.mobility ?? "",
    mobilityNote: candidate.compensation.expectations?.mobilityNote ?? "",
    career: heldCareerOf(candidate).map((entry) => ({
      company: entry.company ?? "",
      title: entry.title ?? "",
      period: entry.period ?? "",
      location: entry.location ?? null,
    })),
  };
}

/**
 * The package's figures as they reopen: the base annual, the bonus as a share of it where there is
 * one, and the allowances as their lines — or, for a total stored before lines existed, one line
 * holding it, so the figure is edited rather than silently replaced.
 */
function compensationFormOf(
  candidate: Candidate,
): Pick<CandidateForm, "baseSalary" | "baseCadence" | "bonus" | "bonusBasis" | "allowanceLines"> {
  const { baseSalary, bonus, allowances, allowanceLines } = candidate.compensation;
  const bonusBasis = bonusBasisOf(baseSalary, bonus);
  return {
    baseSalary: amountOf(baseSalary),
    baseCadence: "annual",
    bonus:
      bonusBasis === "percent" && baseSalary && bonus !== null
        ? `${bonusPercentOf(baseSalary, bonus)}%`
        : amountOf(bonus),
    bonusBasis,
    allowanceLines:
      allowanceLines.length > 0
        ? allowanceLines.map((line) => ({ label: line.label ?? "", amount: amountOf(line.amount) }))
        : allowances !== null
          ? [{ label: "Allowances", amount: amountOf(allowances) }]
          : DEFAULT_ALLOWANCE_LINES,
  };
}

/** A stored figure as the amount field shows it, with thousands separators. */
export function amountOf(amount: number | null): string {
  return amount === null ? "" : formatNumber(amount);
}

/**
 * The stored profile as the request that would store it again unchanged: the server replaces the whole record, so a
 * section save writes over this. Custom columns and contacts are left out — omitted, the server leaves them alone —
 * and so is the status: replayed from a drawer opened before a colleague moved the pill, it moved them straight back.
 */
export function replayOf(candidate: Candidate): SaveCandidatePayload {
  return {
    triageCompanyId: candidate.triageCompanyId,
    fullName: candidate.fullName,
    title: candidate.title ?? undefined,
    seniority: candidate.seniority ?? undefined,
    employerName: candidate.triageCompanyId ? undefined : (candidate.companyName ?? undefined),
    linkedinUrl: candidate.linkedinUrl ?? undefined,
    locationCountry: candidate.locationCountry ?? undefined,
    locationCity: candidate.locationCity ?? undefined,
    yearsExperience: candidate.yearsExperience ?? undefined,
    summary: candidate.summary ?? undefined,
    compensation: { ...candidate.compensation },
    career: heldCareerOf(candidate).map((entry) => ({ ...entry })),
    languages: candidate.languages.slice(0, LANGUAGES_PER_PROFILE),
  };
}

/**
 * The most recent posts a save can carry. Research once stored every post a profile listed, and replaying 26 of them
 * refused every section's save, Summary included; the oldest beyond the limit go on the next save.
 */
function heldCareerOf(candidate: Candidate): Candidate["career"] {
  return candidate.career.slice(0, CAREER_POSTS_PER_PROFILE);
}

/**
 * One section's parsed fields as request keys; empty strings are omitted. Identity's employer is sent only for someone
 * mapped to no company — a named company's snapshot must not be able to disagree with it.
 */
const PATCHES: {
  [S in ProfileFormSection]: (
    parsed: SectionValues<S>,
    mapped: boolean,
  ) => Partial<SaveCandidatePayload>;
} = {
  identity: (parsed, mapped) => ({
    fullName: parsed.fullName,
    title: parsed.title || undefined,
    seniority: (parsed.seniority as CandidateSeniority) || undefined,
    employerName: mapped ? undefined : parsed.employerName || undefined,
    locationCity: parsed.locationCity || undefined,
    locationCountry: parsed.locationCountry || undefined,
    linkedinUrl: parsed.linkedinUrl || undefined,
  }),
  summary: (parsed) => ({ summary: parsed.summary || undefined }),
  experience: (parsed) => ({
    career: parsed.career
      .filter((entry) => entry.company || entry.title || entry.period)
      .map((entry) => ({
        company: entry.company || null,
        title: entry.title || null,
        period: entry.period || null,
        // Research's own field, carried back so a save does not wipe it; a typed row has none.
        ...(entry.location ? { location: entry.location } : {}),
      })),
  }),
  compensation: (parsed) => {
    const baseSalary = annualBaseOf(parsed.baseSalary ?? null, parsed.baseCadence);
    // A line without a figure is a heading nobody filled in, not an allowance of nought.
    const allowanceLines = parsed.allowanceLines
      .filter((line) => line.amount !== undefined)
      .map((line) => ({ label: line.label || null, amount: line.amount ?? null }));
    return {
      compensation: {
        currency: parsed.currency || null,
        baseSalary,
        bonus: bonusAmountOf(baseSalary, parsed.bonus ?? null, parsed.bonusBasis),
        allowances: allowanceTotalOf(allowanceLines.map((line) => line.amount)),
        longTermIncentive: parsed.longTermIncentive ?? null,
        noticePeriod: parsed.noticePeriod || null,
        allowanceLines,
        longTermIncentiveTypes: incentiveTypesFor(
          parsed.longTermIncentive ?? null,
          parsed.longTermIncentiveTypes as LongTermIncentiveType[],
        ),
        expectations: {
          expectedBaseSalary: parsed.expectedBaseSalary ?? null,
          expectedTotalPackage: parsed.expectedTotalPackage ?? null,
          expectedPackageNote: parsed.expectedPackageNote || null,
          mobility: parsed.mobility || null,
          mobilityNote: parsed.mobilityNote || null,
          availableFrom: parsed.availableFrom || null,
        },
      },
    };
  },
  background: (parsed) => ({
    confirmBackground: true,
    yearsExperience: parsed.yearsExperience,
    languages: parsed.languages
      .split(",")
      .map((language) => language.trim())
      .filter(Boolean),
  }),
  note: (parsed) => ({ note: parsed.note || undefined }),
};

type BackgroundChoices = Pick<ParsedCandidateForm, "localNational" | "nationality" | "gender">;

/** The form's three background choices as their own door takes them; each blank is "not recorded". */
export function backgroundChoicesOf(parsed: BackgroundChoices): Omit<PersonBackground, "version"> {
  return {
    localNational: parsed.localNational || null,
    nationality: parsed.nationality || null,
    gender: parsed.gender || null,
  };
}

export function hasBackgroundChoice(parsed: BackgroundChoices): boolean {
  return Boolean(parsed.localNational || parsed.nationality || parsed.gender);
}

export function patchOf<S extends ProfileFormSection>(
  section: S,
  parsed: SectionValues<S>,
  mapped: boolean,
): Partial<SaveCandidatePayload> {
  return PATCHES[section](parsed, mapped);
}

/**
 * The whole form as the request that adds an executive: every section's patch at once, plus the
 * status and the company link, which no section owns. The company link is where the form was opened
 * from; without one the executive lands unmapped, with the employer they were typed with.
 */
export function payloadOf(
  parsed: ParsedCandidateForm,
  triageCompanyId: string | null,
): SaveCandidatePayload {
  const mapped = triageCompanyId !== null;
  return {
    triageCompanyId,
    status: (parsed.status as CandidateStatus) || undefined,
    ...PATCHES.identity(parsed, mapped),
    ...PATCHES.summary(parsed, mapped),
    ...PATCHES.experience(parsed, mapped),
    ...PATCHES.compensation(parsed, mapped),
    ...PATCHES.background(parsed, mapped),
    ...PATCHES.note(parsed, mapped),
    emails: contactInputsOf(parsed.emails),
    phones: contactInputsOf(parsed.phones),
    fullName: parsed.fullName,
  };
}

/** The Contact section on its own: the two channels, edited in place and saved through the contacts write. */
export const contactSectionSchema = z.object({
  emails: contactEntries("email"),
  phones: contactEntries("phone"),
});

export type ContactSectionForm = z.input<typeof contactSectionSchema>;
export type ParsedContactSectionForm = z.output<typeof contactSectionSchema>;

export function contactSectionOf(candidate: Candidate): ContactSectionForm {
  return {
    emails: candidate.contacts.emails.map(contactLineOf),
    phones: candidate.contacts.phones.map(contactLineOf),
  };
}
