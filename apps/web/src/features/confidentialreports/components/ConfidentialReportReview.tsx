import { useRef, useState, type ReactNode } from "react";
import { Icon, ICONS } from "../../../components/layout/Icon";
import { Button, FormError, Input, Modal, TextArea } from "../../../components/ui";
import { cn } from "../../../lib/cn";
import { messageFor } from "../../../lib/errorCodes";
import { countOf, formatInstantDate } from "../../../lib/format";
import { useAuth } from "../../auth/AuthProvider";
import type { CandidateCompensation } from "../../candidates/api/types";
import type { CandidateScorecard } from "../../candidates/api/scorecardTypes";
import { useWorkspaceVocabulary } from "../../workspace/lib/vocabulary";
import type { ConfidentialReport, DraftEntry, DraftField, DraftFieldKey, DraftNotice } from "../api/types";
import {
  chipOf,
  currentPackageOf,
  entryText,
  expectedPackageOf,
  isDirty,
  LONG_FIELDS,
  LONGEST_VALUE,
  longestOf,
  payloadOf,
  sourceOf,
  stateOf,
  valueOf,
  type EntryEdits,
  type EntryList,
  type FieldEdit,
  type FieldEdits,
} from "../lib/reportDraft";
import type { ConfidentialReportActions } from "../lib/useConfidentialReport";
import { SourceChip } from "./SourceChip";

type SectionId =
  "cover" | "details" | "package" | "career" | "education" | "evaluation" | "competencies" | "consultant";

const SECTIONS: readonly { id: SectionId; title: string; hint?: string; fields?: readonly DraftFieldKey[] }[] = [
  { id: "cover", title: "Cover", fields: ["positionTitle", "client"] },
  {
    id: "details",
    title: "Candidate details",
    fields: [
      "candidateName",
      "currentRole",
      "location",
      "nationality",
      "contact",
      "languages",
      "noticePeriod",
      "availableFrom",
      "mobility",
    ],
  },
  { id: "package", title: "Package" },
  { id: "career", title: "Career summary", hint: "Repeats for each employer, with the roles inside" },
  { id: "education", title: "Education and training" },
  { id: "evaluation", title: "Evaluation", fields: ["summary", "brings", "workingStyle", "motivation"] },
  { id: "competencies", title: "Competency assessment" },
  { id: "consultant", title: "Consultant" },
];

/** The Assessment tab's section each evaluation part is read from, as that tab names it. */
const ASSESSMENT_SECTION: Partial<Record<DraftFieldKey, string>> = {
  summary: "Career summary",
  brings: "Core value",
  workingStyle: "Personality & working style",
  motivation: "Motivation for the role",
};

const NOTES: Partial<Record<DraftFieldKey, string>> = {
  nationality: "Only ever from the record — the AI never guesses it.",
  contact: "A personal email, never their employer's. Filled from the record, never sent to the AI.",
  brings: "One point per line.",
};

const NOTICE_LOOK: Record<DraftNotice, { tone: "info" | "warn"; text: string }> = {
  assessmentDraft: {
    tone: "info",
    text: "The assessment is still a draft. Its scores and written report go in as they are now.",
  },
  cvMayBeOutOfDate: {
    tone: "warn",
    text: "This CV may be out of date: the record has them in a role the CV doesn't show as current. The career rows come from the CV.",
  },
  noCv: {
    tone: "warn",
    text: "No CV was chosen. Career and education come from the record, which can be out of date.",
  },
  aiOff: {
    tone: "info",
    text: "AI-drafted assessments are off for this workspace, so nothing was read from the CV or written by the AI.",
  },
};

/**
 * Review confidential report (`PositionConfidentialReport.dc.html`): every value the report will say, with where it
 * came from, in the report's own order. Where the sources disagree the researcher picks; a blank part is left out.
 * Changes go into this report only — the record keeps its own editor. Closing keeps the draft, edits included.
 */
export function ConfidentialReportReview({
  open,
  report,
  candidateName,
  positionTitle,
  compensation,
  scorecard,
  actions,
  onClose,
  onCreated,
}: {
  open: boolean;
  report: ConfidentialReport;
  candidateName: string;
  positionTitle: string;
  compensation: CandidateCompensation | null;
  scorecard: CandidateScorecard | undefined;
  actions: ConfidentialReportActions;
  onClose: () => void;
  onCreated: () => void;
}) {
  const vocabulary = useWorkspaceVocabulary();
  const { user } = useAuth();
  const [fields, setFields] = useState<FieldEdits>({});
  const [entries, setEntries] = useState<EntryEdits>({});
  const [openEvidence, setOpenEvidence] = useState<ReadonlySet<string>>(new Set());
  const scroller = useRef<HTMLDivElement>(null);
  const draft = report.draft;
  if (!draft) return null;

  const fieldOf = (key: DraftFieldKey) => draft.fields.find((field) => field.key === key);
  const states = draft.fields.map((field) => stateOf(field, fields[field.key]));
  const unsettled = states.filter((state) => state === "unsettled").length;
  const empty = states.filter((state) => state === "empty").length;
  const unnamed = valueOf(fieldOf("candidateName")!, fields.candidateName).trim() === "";
  const canCreate = unsettled === 0 && !unnamed;
  const dirty = isDirty(fields, entries);
  const pending = actions.keep.isPending || actions.create.isPending;
  const error = actions.keep.error ?? actions.create.error;

  const forget = () => {
    setFields({});
    setEntries({});
    setOpenEvidence(new Set());
    actions.keep.reset();
    actions.create.reset();
  };

  const handleKeep = () => {
    if (!dirty) {
      forget();
      onClose();
      return;
    }
    actions.keep.mutate(payloadOf(report, fields, entries), {
      onSuccess: () => {
        forget();
        onClose();
      },
    });
  };

  const handleCreate = () => {
    if (!canCreate) return;
    actions.create.mutate(payloadOf(report, fields, entries), {
      onSuccess: () => {
        forget();
        onCreated();
      },
    });
  };

  const setField = (key: DraftFieldKey, edit: FieldEdit) => setFields((current) => ({ ...current, [key]: edit }));
  const setEntry = (list: EntryList, index: number, text: string) =>
    setEntries((current) => ({ ...current, [list]: { ...current[list], [index]: text } }));
  const toggleEvidence = (id: string) =>
    setOpenEvidence((current) => {
      const next = new Set(current);
      if (next.has(id)) next.delete(id);
      else next.add(id);
      return next;
    });

  const waitsOf = (section: (typeof SECTIONS)[number]) =>
    (section.fields ?? []).filter((key) => {
      const field = fieldOf(key);
      return field !== undefined && stateOf(field, fields[key]) !== "set";
    }).length;

  const labelOf = (key: DraftFieldKey) => (key === "client" ? vocabulary.unit : FIELD_LABELS[key]);

  const renderField = (key: DraftFieldKey) => {
    const field = fieldOf(key);
    if (!field) return null;
    const edit = fields[key];
    const state = stateOf(field, edit);
    const { source, from } = sourceOf(field, edit);
    const note =
      state === "empty" && ASSESSMENT_SECTION[key] && field.source === "none" && !edit
        ? `${ASSESSMENT_SECTION[key]} is still empty on the Assessment tab. Write it there, or here for this report only. Left empty, this part is left out.`
        : NOTES[key];
    return (
      <ValueRow
        key={key}
        id={`cr-f-${key}`}
        label={labelOf(key)}
        chip={<SourceChip look={chipOf(source, from, state)} />}
      >
        {state === "unsettled" ? (
          <Choices field={field} label={labelOf(key)} onPick={(index) => setField(key, { picked: index })} />
        ) : (
          <ValueInput
            id={`cr-f-${key}`}
            long={LONG_FIELDS.has(key)}
            maxLength={longestOf(key)}
            value={valueOf(field, edit)}
            missing={state === "empty"}
            onChange={(value) => setField(key, { value })}
          />
        )}
        {field.alternatives.length > 0 && state !== "unsettled" && (
          <p className="mt-1.5 font-mono text-meta text-u-text3">
            {field.alternatives
              .map((choice) => `${chipOf(choice.source, choice.from, "set").label}: ${choice.value}`)
              .join(" · ")}
          </p>
        )}
        {note && <p className="mt-1.5 text-meta text-u-text3">{note}</p>}
        {state !== "unsettled" && !edit && field.evidence.length > 0 && (
          <Evidence id={key} items={field.evidence} open={openEvidence.has(key)} onToggle={() => toggleEvidence(key)} />
        )}
      </ValueRow>
    );
  };

  const renderEntries = (list: EntryList, items: DraftEntry[], long: boolean) =>
    items.map((entry, index) => {
      const id = `cr-${list}-${index}`;
      const text = entryText(items, entries[list], index);
      const edited = entries[list]?.[index] !== undefined;
      const missing = text.trim() === "";
      return (
        <ValueRow
          key={id}
          id={id}
          label={entry.title || "Untitled"}
          chip={<SourceChip look={chipOf(edited ? "you" : entry.source, null, missing ? "empty" : "set")} />}
        >
          <ValueInput
            id={id}
            long={long}
            maxLength={LONGEST_VALUE}
            value={text}
            missing={missing}
            onChange={(value) => setEntry(list, index, value)}
          />
          {missing && <p className="mt-1.5 text-meta text-u-text3">Left empty, this is left out of the report.</p>}
          {!edited && entry.evidence.length > 0 && (
            <Evidence id={id} items={entry.evidence} open={openEvidence.has(id)} onToggle={() => toggleEvidence(id)} />
          )}
        </ValueRow>
      );
    });

  const scrollTo = (id: SectionId) =>
    scroller.current?.querySelector(`#cr-${id}`)?.scrollIntoView({ behavior: "smooth", block: "start" });

  const footLine = unsettled
    ? `Settle ${countOf(unsettled, "value")} where the sources disagree to create the report.`
    : unnamed
      ? "Give the candidate a name to create the report."
      : `${empty ? `${countOf(empty, "part")} ${empty === 1 ? "is" : "are"} empty and will be left out. ` : ""}Changes here go into this report only — to correct the record, edit the Profile.`;

  return (
    <Modal
      open={open}
      onClose={handleKeep}
      title="Review confidential report"
      subtitle={`${candidateName} · ${positionTitle} · Standard template`}
      closeButton
      fills
      className="h-[90dvh] md:w-[1040px]"
      footer={
        <div className="flex w-full flex-wrap items-center gap-x-4 gap-y-2.5">
          <span className="min-w-56 flex-1 text-meta text-u-text3">{footLine}</span>
          <Button variant="secondary" onClick={handleKeep} disabled={pending} loading={actions.keep.isPending}>
            Keep as draft
          </Button>
          <Button onClick={handleCreate} disabled={!canCreate || pending} loading={actions.create.isPending}>
            {actions.create.isPending ? "Creating…" : "Create report"}
          </Button>
        </div>
      }
    >
      <div className="-mx-5 flex min-h-0 flex-1 md:-mx-[22px]">
        <nav
          aria-label="Report sections"
          className="hidden w-[210px] flex-none overflow-y-auto border-e border-u-border px-2.5 py-3.5 md:block"
        >
          {SECTIONS.map((section) => {
            const waits = waitsOf(section);
            return (
              <button
                key={section.id}
                type="button"
                onClick={() => scrollTo(section.id)}
                className="flex w-full items-center gap-2 rounded-u-control px-2.5 py-[7px] text-start text-note font-medium text-u-text2 hover:bg-u-raised hover:text-u-text"
              >
                <span className="min-w-0 flex-1 truncate">{section.title}</span>
                {waits > 0 && (
                  <span
                    aria-label={`${waits} waiting on you`}
                    className="flex-none rounded-full bg-u-signal-tint px-1.5 font-mono text-eyebrow font-bold text-u-signal"
                  >
                    {waits}
                  </span>
                )}
              </button>
            );
          })}
        </nav>

        <div ref={scroller} className="min-w-0 flex-1 overflow-y-auto px-5 pb-6 md:px-6">
          {draft.notices.map((notice) => (
            <NoticeLine key={notice} tone={NOTICE_LOOK[notice].tone}>
              {NOTICE_LOOK[notice].text}
            </NoticeLine>
          ))}

          <Section id="cover" title="Cover">
            {renderField("positionTitle")}
            {renderField("client")}
            <ReadRow label="Date" chip={<SourceChip look={{ label: "Today", tone: "neutral", ai: false }} />}>
              {formatInstantDate(new Date().toISOString())}
            </ReadRow>
            <ReadRow label="Prepared by" chip={<SourceChip look={chipOf("you", null, "set")} />}>
              {user?.fullName}
            </ReadRow>
          </Section>

          <Section id="details" title="Candidate details">
            {SECTIONS[1].fields!.map(renderField)}
          </Section>

          <Section id="package" title="Package">
            <ReadRow
              label="Current package"
              chip={<SourceChip look={chipOf("record", null, currentPackageOf(compensation) ? "set" : "empty")} />}
              note="Filled from the record, never sent to the AI. Change it in Profile → Compensation."
            >
              {currentPackageOf(compensation) ?? "Not recorded — left out of the report"}
            </ReadRow>
            <ReadRow
              label="Expected package"
              chip={<SourceChip look={chipOf("record", null, expectedPackageOf(compensation) ? "set" : "empty")} />}
            >
              {expectedPackageOf(compensation) ?? "Not recorded — left out of the report"}
            </ReadRow>
          </Section>

          <Section id="career" title="Career summary" hint="Repeats for each employer, with the roles inside">
            {draft.career.length > 0 ? (
              <>
                <p className="mt-2 text-meta text-u-text3">
                  One role a line as Title · Dates, its remit on the next line, and each achievement starting “- ”.
                </p>
                {renderEntries("career", draft.career, true)}
              </>
            ) : (
              <EmptyLine>Nothing on the CV or the record — this section is left out.</EmptyLine>
            )}
          </Section>

          <Section id="education" title="Education and training">
            {draft.education.length + draft.training.length > 0 ? (
              <>
                {renderEntries("education", draft.education, false)}
                {renderEntries("training", draft.training, false)}
              </>
            ) : (
              <EmptyLine>Nothing on the CV or the record — this section is left out.</EmptyLine>
            )}
          </Section>

          <Section id="evaluation" title="Evaluation">
            {SECTIONS[5].fields!.map(renderField)}
          </Section>

          <Section id="competencies" title="Competency assessment">
            <Competencies scorecard={scorecard} />
          </Section>

          <Section id="consultant" title="Consultant" last>
            <ReadRow
              label="Consultant"
              chip={<SourceChip look={chipOf("you", null, "set")} />}
              note="From your own profile: whoever creates the report is named on it."
            >
              {[user?.fullName, user?.title, user?.email, user?.phone].filter(Boolean).join(" · ")}
            </ReadRow>
          </Section>

          {error && (
            <div className="mt-4">
              <FormError message={messageFor(error)} />
            </div>
          )}
        </div>
      </div>
    </Modal>
  );
}

const FIELD_LABELS: Record<DraftFieldKey, string> = {
  positionTitle: "Position",
  client: "Business unit",
  candidateName: "Name",
  currentRole: "Current role",
  location: "Location",
  nationality: "Nationality",
  contact: "Contact",
  languages: "Languages",
  noticePeriod: "Notice period",
  availableFrom: "Available from",
  mobility: "Mobility",
  summary: "Summary",
  brings: "What they bring",
  workingStyle: "Working style",
  motivation: "Motivation",
};

function Section({
  id,
  title,
  hint,
  last = false,
  children,
}: {
  id: SectionId;
  title: string;
  hint?: string;
  last?: boolean;
  children: ReactNode;
}) {
  return (
    <section
      id={`cr-${id}`}
      aria-labelledby={`cr-${id}-title`}
      className={cn("pb-1.5 pt-4", !last && "border-b border-u-border")}
    >
      <div className="flex flex-wrap items-baseline gap-x-2.5">
        <h3 id={`cr-${id}-title`} className="m-0 font-mono type-micro-label text-u-text3">
          {title}
        </h3>
        {hint && <span className="font-mono text-meta text-u-text3">· {hint}</span>}
      </div>
      {children}
    </section>
  );
}

function ValueRow({ id, label, chip, children }: { id: string; label: string; chip: ReactNode; children: ReactNode }) {
  return (
    <div className="py-3">
      <div className="mb-1.5 flex items-center gap-2">
        <label htmlFor={id} className="min-w-0 flex-1 text-note font-semibold text-u-text">
          {label}
        </label>
        {chip}
      </div>
      {children}
    </div>
  );
}

function ReadRow({
  label,
  chip,
  note,
  children,
}: {
  label: string;
  chip: ReactNode;
  note?: string;
  children: ReactNode;
}) {
  return (
    <div className="py-3">
      <div className="mb-1.5 flex items-center gap-2">
        <span className="min-w-0 flex-1 text-note font-semibold text-u-text">{label}</span>
        {chip}
      </div>
      <div className="rounded-u-control border border-u-border bg-u-raised px-2.5 py-2 text-body text-u-text2">
        {children}
      </div>
      {note && <p className="mt-1.5 text-meta text-u-text3">{note}</p>}
    </div>
  );
}

function ValueInput({
  id,
  long,
  maxLength,
  value,
  missing,
  onChange,
}: {
  id: string;
  long: boolean;
  maxLength: number;
  value: string;
  missing: boolean;
  onChange: (value: string) => void;
}) {
  const shared = cn("font-sans text-body", missing ? "border-u-signal/55" : "border-u-border");
  const placeholder = missing ? "Needs input — left empty, this part is left out" : undefined;
  return long ? (
    <TextArea
      id={id}
      rows={4}
      maxLength={maxLength}
      value={value}
      placeholder={placeholder}
      onChange={(event) => onChange(event.target.value)}
      className={cn(shared, "min-h-21")}
    />
  ) : (
    <Input
      id={id}
      maxLength={maxLength}
      value={value}
      placeholder={placeholder}
      onChange={(event) => onChange(event.target.value)}
      className={shared}
    />
  );
}

function Choices({ field, label, onPick }: { field: DraftField; label: string; onPick: (index: number) => void }) {
  return (
    <div role="radiogroup" aria-label={`${label}: the sources disagree`} className="grid gap-1.5">
      <span className="text-meta text-u-text3">The sources disagree. Pick the one the report should say:</span>
      {field.alternatives.map((choice, index) => (
        <button
          key={`${choice.source}-${index}`}
          type="button"
          role="radio"
          aria-checked="false"
          onClick={() => onPick(index)}
          className="flex w-full items-start gap-2.5 rounded-lg border border-u-border bg-u-raised px-3 py-2.5 text-start hover:border-u-accent"
        >
          <SourceChip look={chipOf(choice.source, choice.from, "set")} />
          <span className="min-w-0 flex-1">
            <span className="block text-note font-semibold text-u-text">{choice.value}</span>
            {choice.quote && <span className="mt-0.5 block text-meta italic text-u-text3">“{choice.quote}”</span>}
          </span>
        </button>
      ))}
    </div>
  );
}

function Evidence({
  id,
  items,
  open,
  onToggle,
}: {
  id: string;
  items: { from: string; quote: string | null }[];
  open: boolean;
  onToggle: () => void;
}) {
  const listId = `cr-evidence-${id}`;
  return (
    <>
      <button
        type="button"
        onClick={onToggle}
        aria-expanded={open}
        aria-controls={listId}
        className="mt-1.5 font-mono text-meta font-medium text-u-text3 hover:text-u-text"
      >
        {open ? "Hide where this came from" : "Where this came from"}
      </button>
      {open && (
        <ul id={listId} className="mt-1.5 grid gap-1.5">
          {items.map((item, index) => (
            <li key={index} className="border-s-2 border-u-border-strong py-0.5 ps-2.5">
              <span className="block font-mono text-eyebrow font-semibold text-u-text3">{item.from}</span>
              {item.quote && <span className="mt-0.5 block text-meta text-u-text2">“{item.quote}”</span>}
            </li>
          ))}
        </ul>
      )}
    </>
  );
}

function Competencies({ scorecard }: { scorecard: CandidateScorecard | undefined }) {
  const panels = (scorecard?.panels ?? []).filter((panel) => panel.criteria.length > 0);
  if (!scorecard || scorecard.scoredCount === 0) {
    return <EmptyLine>Nothing is scored on the Assessment tab yet, so the report leaves this section out.</EmptyLine>;
  }
  return (
    <>
      <p className="mt-2 text-meta text-u-text3">
        From the Assessment tab, as scored now. To change a score, change it there; the report follows.
      </p>
      {panels.map((panel) => (
        <div key={panel.panel} className="mt-3">
          <div className="mb-1.5 font-mono type-micro-label text-u-text3">
            {panel.panel === "technical" ? "Technical" : "Behavioural"} · {panel.share}%
          </div>
          {panel.criteria.map((criterion) => (
            <div
              key={criterion.name}
              className="grid grid-cols-[minmax(0,1fr)_44px_120px_52px] items-center gap-2.5 border-t border-u-border py-1.5"
            >
              <span className="truncate text-note font-medium text-u-text">{criterion.name}</span>
              <span className="font-mono text-meta text-u-text3">{Math.round(criterion.weightInPanel)}%</span>
              <span aria-hidden="true" className="block h-1.5 rounded-full bg-u-raised">
                <span
                  className="block h-full rounded-full bg-u-accent"
                  style={{ width: `${(criterion.score ?? 0) * 10}%` }}
                />
              </span>
              <span className="text-end font-mono text-meta font-semibold text-u-text">
                {criterion.score === null ? "—" : `${criterion.score} / 10`}
              </span>
            </div>
          ))}
        </div>
      ))}
    </>
  );
}

function NoticeLine({ tone, children }: { tone: "info" | "warn"; children: ReactNode }) {
  return (
    <div
      role="note"
      className={cn(
        "mt-3 flex gap-2 rounded-u-control border px-3 py-2.5 text-meta text-u-text2",
        tone === "info" ? "border-u-inferred/35 bg-u-inferred-tint" : "border-u-signal/40 bg-u-signal-tint",
      )}
    >
      <Icon
        d={tone === "info" ? ICONS.info : ICONS.warning}
        size={14}
        className={cn("mt-0.5 flex-none", tone === "info" ? "text-u-inferred" : "text-u-signal")}
      />
      <span>{children}</span>
    </div>
  );
}

function EmptyLine({ children }: { children: ReactNode }) {
  return <p className="mt-2 pb-2 text-meta text-u-text3">{children}</p>;
}
