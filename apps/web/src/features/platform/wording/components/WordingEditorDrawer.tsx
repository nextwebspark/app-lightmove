import { useMutation, useQuery, useQueryClient } from "@tanstack/react-query";
import { useState } from "react";
import { Button, Field, FormError, LinesSkeleton, TextArea, useToast } from "../../../../components/ui";
import { Drawer, DrawerFooter } from "../../../../components/ui/Drawer";
import { PanelCloseButton } from "../../../../components/ui/PanelCloseButton";
import { formatInstantDate, formatInstantDateTime } from "../../../../lib/datetime/format";
import { codeOf, messageFor } from "../../../../lib/errorCodes";
import { fieldErrorsFrom } from "../../../../lib/formErrors";
import { useWording } from "../../../../lib/wording/useWording";
import * as wordingApi from "../api/wordingApi";
import type { WordingEntry } from "../api/types";
import { DRAFT_NOTE_LIMIT, KIND_LABELS, placeholderHint, placeholderProblems, previewsOf, statusOf } from "../lib/wordingLabels";
import { platformWording } from "../wording";
import { WordingPill } from "./WordingPill";

const TEXTS = [
  "plainTextHint",
  "shippedChanged",
  "setAside",
  "outdatedDraft",
  "emailFrame",
  "draftSaved",
  "draftDiscarded",
] as const;

/** One text: what shipped, what serves, and the draft a super admin is writing, with its preview and history. */
export function WordingEditorDrawer({ entry, onClose }: { entry: WordingEntry; onClose: () => void }) {
  const queryClient = useQueryClient();
  const toast = useToast();
  const words = useWording(platformWording, TEXTS);
  const current = entry.draft ? (entry.draft.text ?? entry.shippedText) : entry.servedText;
  const [text, setText] = useState(current);
  const [note, setNote] = useState(entry.draft?.note ?? "");
  const [fieldError, setFieldError] = useState<string | null>(null);
  const [formError, setFormError] = useState<string | null>(null);

  const history = useQuery({
    queryKey: wordingApi.WORDING_HISTORY_KEY(entry.key),
    queryFn: ({ signal }) => wordingApi.getHistory(entry.key, signal),
  });

  const settled = (message: string) => {
    void queryClient.invalidateQueries({ queryKey: wordingApi.WORDING_KEY });
    toast.success(message);
    onClose();
  };
  const refused = (error: unknown) => {
    const { fields, formMessage } = fieldErrorsFrom<"text">(error, { text: "text" });
    setFieldError(fields.text ?? null);
    setFormError(codeOf(error) === "PLATFORM_STEP_UP_REQUIRED" ? null : fields.text ? null : formMessage);
  };
  const save = useMutation({
    mutationFn: () => {
      const trimmed = text.trim();
      return wordingApi.saveDraft(entry.key, trimmed === entry.shippedText ? null : trimmed, note.trim());
    },
    onSuccess: () => settled(words.draftSaved()),
    onError: refused,
  });
  const discard = useMutation({
    mutationFn: () => wordingApi.discardDraft(entry.key),
    onSuccess: () => settled(words.draftDiscarded()),
    onError: refused,
  });

  const { missing, extra } = placeholderProblems(entry, text);
  const tooLong = text.trim().length > entry.maxLength;
  // What the server would store and whether it would take it (PlatformWordingService.changesNothing): a save that
  // changes nothing is refused there, except re-checking an edit the shipped text moved under, or an outdated draft.
  const trimmed = text.trim();
  const stored = trimmed === entry.shippedText ? null : trimmed;
  const changesNothing = entry.liveText === null ? stored === null : stored !== null && stored === entry.liveText && entry.status === "EDITED";
  const sameAsDraft = entry.draft !== null && stored === entry.draft.text;
  const changesNote = entry.draft !== null && note.trim() !== (entry.draft.note ?? "");
  const saveHeld =
    !trimmed || tooLong || missing.length > 0 || extra.length > 0 || changesNothing ||
    (sameAsDraft && !changesNote && !entry.draft?.outdated);
  const placeholderLine =
    missing.length > 0
      ? `Keep ${missing.map((name) => `{${name}}`).join(" and ")} exactly as written. It is filled in for each reader.`
      : extra.length > 0
        ? `Take out ${extra.map((name) => `{${name}}`).join(" and ")}: only the words this text shipped with are filled in.`
        : null;
  const status = statusOf(entry);

  return (
    <Drawer open onClose={onClose} label={`${entry.page}, ${entry.area}`} wide>
      <PanelCloseButton onClose={onClose} />
      <div className="flex-none border-b border-u-border px-5 py-4 pr-12">
        <div className="flex flex-wrap items-center gap-2">
          <h2 className="text-lead font-semibold">
            {entry.page} › {entry.area}
          </h2>
          <WordingPill tone={status.tone}>{status.label}</WordingPill>
        </div>
        <div className="mt-0.5 break-all font-u-num text-xs text-u-text3">
          {entry.key} · {KIND_LABELS[entry.kind]}
        </div>
      </div>
      <div className="min-h-0 flex-1 overflow-y-auto px-5 py-4">
        {entry.status === "SHIPPED_TEXT_CHANGED" && <Banner>{words.shippedChanged()}</Banner>}
        {entry.status === "EDIT_SET_ASIDE" && <Banner>{words.setAside()}</Banner>}
        {entry.draft?.outdated && <Banner>{words.outdatedDraft()}</Banner>}
        <FormError message={formError} />

        <Label>Shipped text</Label>
        <p className="rounded-md bg-u-sunken px-3 py-2 text-body text-u-text2">{entry.shippedText}</p>
        {entry.liveText !== null && (
          <>
            <Label>
              {entry.lastChangedAt
                ? `Live now · release ${entry.lastChangedVersion} · ${formatInstantDate(entry.lastChangedAt)} · ${entry.lastChangedBy ?? "Former member"}`
                : "Live now"}
            </Label>
            <p className="rounded-md bg-u-inferred-tint px-3 py-2 text-body text-u-text">{entry.liveText}</p>
          </>
        )}

        <div className="mt-4" />
        <Field label="Your wording" error={fieldError ?? placeholderLine ?? undefined}>
          <TextArea
            rows={entry.kind === "email" ? 5 : 3}
            value={text}
            invalid={!!fieldError || !!placeholderLine || tooLong}
            onChange={(event) => {
              setText(event.target.value);
              setFieldError(null);
            }}
          />
        </Field>
        <div className="mt-1.5 flex flex-wrap items-center gap-1.5">
          {entry.placeholders.length > 0 && <span className="text-xs text-u-text3">Insert</span>}
          {entry.placeholders.map((name) => (
            <button
              key={name}
              type="button"
              title={placeholderHint(name)}
              onClick={() => setText((held) => `${held}${held.endsWith(" ") ? "" : " "}{${name}}`)}
              className="rounded-full border border-u-border-strong px-2 py-0.5 font-u-num text-xs text-u-accent hover:border-u-accent"
            >
              {`{${name}}`}
            </button>
          ))}
          <span className={tooLong ? "ml-auto font-u-num text-xs text-u-offlimits" : "ml-auto font-u-num text-xs text-u-text3"}>
            {text.trim().length} / {entry.maxLength}
          </span>
        </div>
        <p className="mt-1.5 text-xs text-u-text3">{words.plainTextHint()}</p>

        <Label>Preview</Label>
        {entry.kind === "email" ? (
          <>
            <div className="rounded-lg bg-u-sunken p-4">
              <div className="mx-auto max-w-[420px] rounded-md border border-u-border bg-u-surface px-5 py-4 text-body text-u-text">
                <div className="font-semibold">Uncava</div>
                <p className="mt-3">Hi Amara,</p>
                <p className="mt-2 rounded outline-2 outline-offset-2 outline-dashed outline-u-accent">{previewsOf(text)[0].text}</p>
              </div>
            </div>
            <p className="mt-1.5 text-xs text-u-text3">{words.emailFrame()}</p>
          </>
        ) : (
          <div className="grid gap-2.5 md:grid-cols-2">
            {previewsOf(text).map((preview) => (
              <div key={preview.mode} className="min-w-0">
                <div className="mb-1 text-xs text-u-text3">{preview.mode}</div>
                <div className="rounded-lg border border-u-border-strong bg-u-sunken px-3 py-2.5 text-body font-medium text-u-text">
                  {preview.text}
                </div>
              </div>
            ))}
          </div>
        )}

        <div className="mt-4" />
        <Field label="Change note">
          <TextArea
            rows={2}
            maxLength={DRAFT_NOTE_LIMIT}
            value={note}
            placeholder="Why this wording, for whoever reads the history later"
            onChange={(event) => setNote(event.target.value)}
          />
        </Field>

        <Label>History</Label>
        {history.isPending ? (
          <LinesSkeleton lines={2} />
        ) : history.isError ? (
          <FormError message={messageFor(history.error)} />
        ) : (
          <ul>
            {history.data.map((line) => (
              <li key={line.version} className="border-t border-u-border py-2.5">
                <p className="text-body text-u-text">{line.to}</p>
                <p className="mt-0.5 text-xs text-u-text3">
                  Release {line.version} · {line.publishedBy ?? "Former member"} · {formatInstantDateTime(line.publishedAt)} · “{line.note}”
                </p>
              </li>
            ))}
            <li className="border-t border-u-border py-2.5">
              <p className="text-body text-u-text">{entry.shippedText}</p>
              <p className="mt-0.5 text-xs text-u-text3">Shipped</p>
            </li>
          </ul>
        )}
      </div>
      <DrawerFooter>
        {(entry.liveText !== null || entry.draft !== null) && text.trim() !== entry.shippedText && (
          <button type="button" onClick={() => setText(entry.shippedText)} className="text-body font-medium text-u-accent">
            Reset to shipped
          </button>
        )}
        <span className="flex-1" />
        {entry.draft && (
          <Button type="button" variant="secondary" loading={discard.isPending} onClick={() => discard.mutate()}>
            Discard draft
          </Button>
        )}
        <Button type="button" loading={save.isPending} disabled={saveHeld} onClick={() => save.mutate()}>
          Save draft
        </Button>
      </DrawerFooter>
    </Drawer>
  );
}

function Label({ children }: { children: string }) {
  return <div className="mb-1.5 mt-4 type-micro-label font-mono text-u-text3">{children}</div>;
}

function Banner({ children }: { children: string }) {
  return <p className="mb-3 rounded-lg border border-u-accent bg-u-accent-tint px-3 py-2 text-body text-u-text">{children}</p>;
}
