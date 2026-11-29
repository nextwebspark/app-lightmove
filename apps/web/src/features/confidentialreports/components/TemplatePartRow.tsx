import { useState } from "react";
import { Button, Select, TextArea } from "../../../components/ui";
import { cn } from "../../../lib/cn";
import type { ReportTemplate, TemplateIfEmpty, TemplatePart, TemplatePartChange } from "../api/types";
import {
  AI_WRITES,
  changeFor,
  fieldGroupsFor,
  filledWithOf,
  IF_EMPTY_OPTIONS,
  KEPT_AS_IS,
  kindLabelOf,
} from "../lib/reportTemplates";
import { TemplatePill } from "./TemplatePills";

const LONGEST_INSTRUCTION = 500;

/**
 * One part on the field review page (`SettingsReportTemplatesReview.dc.html`): what the template asks in its own
 * words, what fills it, and what an empty value does. A change is kept the moment it is made.
 */
export function TemplatePartRow({
  template,
  part,
  depth,
  pending,
  onChange,
  onConfirm,
}: {
  template: ReportTemplate;
  part: TemplatePart;
  depth: number;
  pending: boolean;
  onChange: (change: TemplatePartChange) => void;
  onConfirm: () => void;
}) {
  const filledWith = filledWithOf(part);
  const kind = kindLabelOf(part);
  const fills = filledWith !== KEPT_AS_IS;
  const writtenByAi = filledWith === AI_WRITES;
  const groups = fieldGroupsFor(part, template.fields);

  return (
    <div
      data-testid={`part-${part.id}`}
      className={cn(
        "grid grid-cols-1 items-start gap-x-3.5 gap-y-2 rounded-u-control border px-3 py-2.5",
        PART_COLUMNS,
        INDENTS[Math.min(depth, INDENTS.length - 1)],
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
            disabled={pending || template.taggedByHand}
            onChange={(event) => onChange(changeFor(template, part, event.target.value))}
          >
            {groups.map((group) => (
              <optgroup key={group.label} label={group.label}>
                {group.fields.map((field) => (
                  <option key={field.key} value={field.key}>
                    {group.label} · {field.label}
                  </option>
                ))}
              </optgroup>
            ))}
            <option value={AI_WRITES}>AI writes it</option>
            <option value={KEPT_AS_IS}>Kept as it is</option>
          </Select>
          {kind && <TemplatePill tone={kind.tone}>{kind.label}</TemplatePill>}
        </div>
        {writtenByAi && (
          <Instruction
            key={part.instruction ?? ""}
            saved={part.instruction ?? ""}
            pending={pending}
            onSave={(instruction) => onChange(changeFor(template, part, AI_WRITES, { instruction }))}
          />
        )}
        {part.sensitive && (
          <p className="mt-2 text-note text-u-text3">
            Never written or guessed by the AI. Filled only from what the candidate wrote or a researcher entered;
            otherwise as set beside it.
          </p>
        )}
        {template.taggedByHand && (
          <p className="mt-2 text-note text-u-text3">
            This template carries its own tags: change what fills a part in Word and replace the file.
          </p>
        )}
      </div>

      <div className="min-w-0">
        {fills ? (
          <Select
            density="compact"
            aria-label={`If “${part.asks}” is empty`}
            value={part.ifEmpty}
            disabled={pending}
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
            {part.kind === "unsupported"
              ? "The reading could not place this part. Pick what fills it, or keep it as it is."
              : "Check what fills this part, then confirm it."}
          </span>
          <Button size="xs" variant="secondary" disabled={pending} onClick={onConfirm}>
            Confirm
          </Button>
        </div>
      )}
      {part.confirmed && !part.flagged && (
        <div className="text-note font-medium text-u-direct md:col-span-3">✓ Confirmed</div>
      )}
    </div>
  );
}

const INDENTS = ["", "ms-[18px]", "ms-[36px]", "ms-[54px]"];

/** Template asks · Filled with · If empty, shared by the rows and the head above them. */
export const PART_COLUMNS = "md:grid-cols-[minmax(0,0.9fr)_minmax(0,1.4fr)_minmax(0,150px)]";

/** The instruction the AI writes the part to, kept when the admin leaves the box. */
function Instruction({ saved, pending, onSave }: { saved: string; pending: boolean; onSave: (text: string) => void }) {
  const [draft, setDraft] = useState(saved);
  const trimmed = draft.trim();
  return (
    <label className="mt-2 block">
      <span className="mb-1 block type-micro-label font-mono text-u-text3">Instruction to the AI</span>
      <TextArea
        rows={2}
        value={draft}
        maxLength={LONGEST_INSTRUCTION}
        disabled={pending}
        invalid={trimmed === ""}
        onChange={(event) => setDraft(event.target.value)}
        onBlur={() => {
          if (trimmed !== "" && trimmed !== saved.trim()) onSave(trimmed);
        }}
      />
      {trimmed === "" && (
        <span role="alert" className="mt-1 block text-note text-u-offlimits">
          Say what the AI should write here.
        </span>
      )}
    </label>
  );
}
