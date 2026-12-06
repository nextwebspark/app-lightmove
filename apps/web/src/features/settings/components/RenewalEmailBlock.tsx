import { useMutation, useQuery, useQueryClient } from "@tanstack/react-query";
import { useState } from "react";
import { Button, Field, FormError, Input, TextArea, useToast } from "../../../components/ui";
import { ApiRequestError } from "../../../lib/apiClient";
import { formatInstantDate } from "../../../lib/datetime";
import { messageFor } from "../../../lib/errorCodes";
import * as templateApi from "../api/privacyEmailTemplateApi";
import { settingsWording } from "../wording";

const VARIABLE = /\{\{\s*([^{}]*?)\s*\}\}/g;

const SAMPLE: Record<string, string> = {
  firstName: "Fatima",
  agreedOn: "14 Oct 2024",
  endsOn: "14 Oct 2026",
};

function unknownVariablesOf(text: string, known: readonly string[]): string[] {
  return [...new Set([...text.matchAll(VARIABLE)].map((match) => match[1]).filter((name) => !known.includes(name)))];
}

type Caret = { field: "subject" | "body"; at: number };

function inserted(text: string, at: number, token: string): string {
  const position = Math.min(at, text.length);
  return text.slice(0, position) + token + text.slice(position);
}

function filled(text: string, values: Record<string, string>): string {
  return text.replace(VARIABLE, (_, name: string) => values[name] ?? "");
}

/**
 * Candidate privacy's Renewal email (#1477, `SettingsDataRetention.dc.html`): the firm's own subject and words for the
 * renewal, previewed with sample values. The frame is Uncava's and drawn as fixed — the firm named as responsible,
 * the Choose your answer button, the notice and rights line, and the footer — so no edit can remove it.
 */
export function RenewalEmailBlock({ firmName, keepOnFileMonths }: { firmName: string; keepOnFileMonths: number }) {
  const queryClient = useQueryClient();
  const toast = useToast();
  const template = useQuery({
    queryKey: templateApi.RENEWAL_TEMPLATE_KEY,
    queryFn: ({ signal }) => templateApi.getRenewalTemplate(signal),
  });
  const [editing, setEditing] = useState(false);
  const [subject, setSubject] = useState("");
  const [body, setBody] = useState("");
  const [error, setError] = useState<string | null>(null);
  const [caret, setCaret] = useState<Caret>({ field: "body", at: Number.MAX_SAFE_INTEGER });

  const onSaved = (next: templateApi.PrivacyEmailTemplate, message: string) => {
    queryClient.setQueryData(templateApi.RENEWAL_TEMPLATE_KEY, next);
    setEditing(false);
    toast.success(message);
  };
  const save = useMutation({
    mutationFn: () => templateApi.putRenewalTemplate(subject.trim(), body.trim()),
    onSuccess: (next) => onSaved(next, settingsWording.text("renewalEmailBlock.renewalEmailSavedRecordedIn")),
    onError: (failure) =>
      setError(
        failure instanceof ApiRequestError && Object.values(failure.fieldErrors).length > 0
          ? `${Object.values(failure.fieldErrors)[0]}.`
          : messageFor(failure),
      ),
  });
  const reset = useMutation({
    mutationFn: () => templateApi.resetRenewalTemplate(),
    onSuccess: (next) => onSaved(next, settingsWording.text("renewalEmailBlock.backToUncavasWording")),
    onError: (failure) => setError(messageFor(failure)),
  });

  if (template.isError) {
    return (
      <div role="group" aria-label="Renewal email" className="mt-3 border-t border-u-border pt-3">
        <FormError message={`Renewal email: ${messageFor(template.error)}`} />
      </div>
    );
  }
  if (!template.isSuccess) return null;
  const saved = template.data;
  const unknown = unknownVariablesOf(`${subject} ${body}`, saved.variables);
  const values = { ...SAMPLE, firmName, months: String(keepOnFileMonths) };
  const startEditing = () => {
    setSubject(saved.subject);
    setBody(saved.body);
    setError(null);
    setCaret({ field: "body", at: saved.body.length });
    setEditing(true);
  };

  return (
    <div role="group" aria-label="Renewal email" className="mt-3 border-t border-u-border pt-3">
      <div className="flex flex-wrap items-center gap-2.5">
        <span className="min-w-0 flex-1">
          <span className="block text-note font-medium text-u-text">Renewal email</span>
          <span className="mt-0.5 block font-mono text-meta text-u-text3">
            {saved.custom
              ? `Your own wording${saved.updatedByName ? ` · edited ${formatInstantDate(saved.updatedAt)} by ${saved.updatedByName}` : ""}`
              : "Uncava's default wording"}
          </span>
        </span>
        {!editing && (
          <Button variant="secondary" size="sm" onClick={startEditing}>
            Edit wording
          </Button>
        )}
      </div>
      {editing && (
        <div className="mt-3">
          <FormError message={error} />
          <div className="grid gap-3.5 md:grid-cols-2">
            <div>
              <Field label="Subject">
                <Input
                  value={subject}
                  maxLength={200}
                  onChange={(event) => setSubject(event.target.value)}
                  onSelect={(event) =>
                    setCaret({ field: "subject", at: event.currentTarget.selectionStart ?? subject.length })
                  }
                />
              </Field>
              <Field label="Message">
                <TextArea
                  rows={8}
                  maxLength={4000}
                  value={body}
                  onChange={(event) => setBody(event.target.value)}
                  onSelect={(event) => setCaret({ field: "body", at: event.currentTarget.selectionStart })}
                />
              </Field>
              <div className="flex flex-wrap items-center gap-1.5">
                <span className="font-mono text-meta text-u-text3">Insert</span>
                {saved.variables.map((name) => (
                  <button
                    key={name}
                    type="button"
                    onClick={() => {
                      const token = `{{${name}}}`;
                      const write = caret.field === "subject" ? setSubject : setBody;
                      write((current) => inserted(current, caret.at, token));
                      setCaret({ field: caret.field, at: caret.at + token.length });
                    }}
                    className="rounded-full border border-u-border-strong px-2 py-0.5 font-mono text-meta text-u-text2 hover:text-u-text"
                  >
                    {`{{${name}}}`}
                  </button>
                ))}
              </div>
              {unknown.length > 0 && (
                <p role="alert" className="mt-2 font-mono text-meta text-u-offlimits">
                  {settingsWording.text("renewalEmailBlock.notAVariableUseOne", {
                    variables: unknown.map((name) => `{{${name}}}`).join(", "),
                  })}
                </p>
              )}
            </div>
            <div aria-label="Renewal preview" role="region" className="rounded-u-chip border border-u-border bg-u-surface px-3.5 py-3">
              <div className="font-mono text-meta text-u-text3">
                {settingsWording.text("renewalEmailBlock.fromViaUncava", {
                  firmName: firmName ?? "",
                })}
              </div>
              <div className="mt-1 text-note font-semibold text-u-text">{filled(subject, values)}</div>
              {filled(body, values)
                .split(/\n\s*\n/)
                .filter((paragraph) => paragraph.trim())
                .map((paragraph, index) => (
                  <p key={index} className="mt-2 text-note text-u-text2">
                    {paragraph.trim()}
                  </p>
                ))}
              <p className="mt-2.5 border-t border-dashed border-u-border pt-2 font-mono text-meta text-u-text3">
                {settingsWording.text("renewalEmailBlock.alwaysAddedTheChooseYour", {
                  firmName: firmName ?? "",
                })}
              </p>
            </div>
          </div>
          <div className="mt-3 flex flex-wrap justify-end gap-2">
            <Button
              variant="ghost"
              size="sm"
              className="mr-auto"
              disabled={!saved.custom}
              loading={reset.isPending}
              onClick={() => reset.mutate()}
            >
              Reset to Uncava&apos;s wording
            </Button>
            <Button variant="secondary" size="sm" onClick={() => setEditing(false)}>
              Cancel
            </Button>
            <Button
              size="sm"
              loading={save.isPending}
              disabled={unknown.length > 0 || !subject.trim() || !body.trim()}
              onClick={() => save.mutate()}
            >
              Save wording
            </Button>
          </div>
        </div>
      )}
    </div>
  );
}
