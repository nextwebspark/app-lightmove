import { useState } from "react";
import { Button, Field, Select, TextArea } from "../../../components/ui";
import { cn } from "../../../lib/cn";
import { useWorkspaceVocabulary } from "../../workspace/lib/vocabulary";
import type { ReportTemplate, TemplateField, TemplateIfEmpty, TemplatePart, TemplatePartChange } from "../api/types";
import {
  AI_WRITES,
  changeFor,
  fieldGroupsFor,
  filledWithOf,
  IF_EMPTY_OPTIONS,
  KEPT_AS_IS,
  kindLabelOf,
  LEFT_OUT,
  needsInstruction,
} from "../lib/reportTemplates";
import { TemplatePill } from "./TemplatePills";
import { confidentialReportsWording } from "../wording";

const LONGEST_INSTRUCTION = 500;
const POSITION_CLIENT = "position.client";

/** Template asks · Filled with · If empty, shared by the rows and the head above them. */
export const PART_COLUMNS = "md:grid-cols-[minmax(0,0.9fr)_minmax(0,1.4fr)_minmax(0,150px)]";

const INDENTS = ["", "md:ms-[18px]", "md:ms-[36px]", "md:ms-[54px]"];

/** How far a part, or the label of a repeat, sits in: a step a repeat, on a screen wide enough to show it. */
export function indentOf(depth: number): string {
  return INDENTS[Math.min(Math.max(depth, 0), INDENTS.length - 1)];
}

/**
 * One part on the field review page (`SettingsReportTemplatesReview.dc.html`): what the template asks in its own
 * words, what fills it, and what an empty value does. A change is kept the moment it is made.
 */
export function TemplatePartRow({
  template,
  part,
  pending,
  onChange,
  onConfirm,
}: {
  template: ReportTemplate;
  part: TemplatePart;
  pending: boolean;
  onChange: (change: TemplatePartChange) => void;
  onConfirm: () => void;
}) {
  const vocabulary = useWorkspaceVocabulary();
  const filledWith = filledWithOf(part);
  const kind = kindLabelOf(part);
  const fills = filledWith !== KEPT_AS_IS && filledWith !== LEFT_OUT;
  const unplaced = part.kind === "unsupported";
  const writtenByAi = filledWith === AI_WRITES;
  const groups = fieldGroupsFor(part, template.fields);
  const labelOf = (field: TemplateField) => (field.key === POSITION_CLIENT ? vocabulary.unit : field.label);
  const waitsForInstruction = needsInstruction(part);

  const handleConfirm = () => {
    if (writtenByAi && !part.label) {
      onChange(changeFor(template, part, AI_WRITES));
    } else {
      onConfirm();
    }
  };

  return (
    <div
      data-testid={`part-${part.id}`}
      className={cn(
        "grid grid-cols-1 items-start gap-x-3.5 gap-y-2 rounded-u-control border px-3 py-2.5",
        PART_COLUMNS,
        indentOf(part.within.length),
        part.flagged ? "border-u-inferred/45 bg-u-inferred-tint" : "border-u-border bg-u-surface",
      )}
    >
      <div className="min-w-0">
        <div className="text-body text-u-text">“{part.asks}”</div>
        {part.guidance && (
          <span className="mt-1 block">
            <TemplatePill tone="neutral">Guidance text · replaced by content</TemplatePill>
          </span>
        )}
      </div>

      <div className="min-w-0">
        <div className="flex items-center gap-2">
          <Select
            density="compact"
            aria-label={`What fills “${part.asks}”`}
            value={filledWith}
            disabled={template.taggedByHand}
            onChange={(event) => onChange(changeFor(template, part, event.target.value))}
          >
            {groups.map((group) => (
              <optgroup key={group.label} label={group.label}>
                {group.fields.map((field) => (
                  <option key={field.key} value={field.key}>
                    {labelOf(field)}
                  </option>
                ))}
              </optgroup>
            ))}
            {!part.picture && <option value={AI_WRITES}>AI writes it</option>}
            <option value={KEPT_AS_IS}>Kept as it is</option>
            <option value={LEFT_OUT}>Left out of the report</option>
          </Select>
          {kind && <TemplatePill tone={kind.tone}>{kind.label}</TemplatePill>}
        </div>
        {writtenByAi && (
          <Instruction
            key={part.instruction ?? ""}
            saved={part.instruction ?? ""}
            onSave={(instruction) => onChange(changeFor(template, part, AI_WRITES, { instruction }))}
          />
        )}
        {part.sensitive && (
          <p className="mt-2 text-note text-u-text3">
            {confidentialReportsWording.text("templatePartRow.neverWrittenOrGuessedBy")}
          </p>
        )}
        {template.taggedByHand && (
          <p className="mt-2 text-note text-u-text3">
            {confidentialReportsWording.text("templatePartRow.thisTemplateCarriesItsOwn")}
          </p>
        )}
      </div>

      <div className="min-w-0">
        {fills ? (
          <Select
            density="compact"
            aria-label={`If “${part.asks}” is empty`}
            value={part.ifEmpty}
            onChange={(event) =>
              onChange(changeFor(template, part, filledWith, { ifEmpty: event.target.value as TemplateIfEmpty }))
            }
          >
            {IF_EMPTY_OPTIONS.map((option) => (
              <option key={option.value} value={option.value}>
                {option.label}
              </option>
            ))}
          </Select>
        ) : (
          <span className="text-note text-u-text3">—</span>
        )}
      </div>

      {part.flagged && (
        <div className="flex flex-wrap items-center gap-2 md:col-span-3">
          <TemplatePill tone="inferred">AI unsure · confirm</TemplatePill>
          <span className="min-w-0 flex-1 text-note text-u-text2">
            {unplaced
              ? confidentialReportsWording.text("templatePartRow.theReadingCouldNotPlace")
              : waitsForInstruction
                ? confidentialReportsWording.text("templatePartRow.sayWhatTheAiShould")
                : confidentialReportsWording.text("templatePartRow.checkWhatFillsThisPart")}
          </span>
          {unplaced && (
            <Button
              size="xs"
              variant="secondary"
              disabled={pending || template.taggedByHand}
              onClick={() => onChange(changeFor(template, part, LEFT_OUT))}
            >
              Leave out
            </Button>
          )}
          <Button size="xs" variant="secondary" disabled={pending || waitsForInstruction} onClick={handleConfirm}>
            {unplaced ? "Keep as written" : "Confirm"}
          </Button>
        </div>
      )}
      {part.confirmed && !part.flagged && (
        <div className="text-note font-medium text-u-direct md:col-span-3">✓ Confirmed</div>
      )}
    </div>
  );
}

/** The instruction the AI writes the part to, kept when the admin leaves the box. */
function Instruction({ saved, onSave }: { saved: string; onSave: (text: string) => void }) {
  const [draft, setDraft] = useState(saved);
  const trimmed = draft.trim();
  return (
    <div className="mt-2">
      <Field label="Instruction to the AI" error={trimmed === ""
        ? confidentialReportsWording.text("templatePartRow.sayWhatTheAiShouldWrite")
        : undefined}>
        <TextArea
          rows={2}
          value={draft}
          maxLength={LONGEST_INSTRUCTION}
          invalid={trimmed === ""}
          onChange={(event) => setDraft(event.target.value)}
          onBlur={() => {
            if (trimmed !== "" && trimmed !== saved.trim()) onSave(trimmed);
          }}
        />
      </Field>
    </div>
  );
}
