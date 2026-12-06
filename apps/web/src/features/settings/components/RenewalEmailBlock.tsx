import { useMutation, useQuery, useQueryClient } from "@tanstack/react-query";
import { useState } from "react";
import { Button, Field, FormError, Input, TextArea, useToast } from "../../../components/ui";
import { Modal } from "../../../components/ui/Modal";
import { ApiRequestError } from "../../../lib/apiClient";
import { formatInstantDate } from "../../../lib/datetime";
import { messageFor } from "../../../lib/errorCodes";
import * as templateApi from "../api/privacyEmailTemplateApi";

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
 * Candidate privacy's Reminder email (#1477, `SettingsDataRetention.dc.html`): the firm's own subject and words for the
 * renewal, sent once 30 days before all-roles consent ends, previewed with sample values. The frame is Uncava's and drawn as fixed — the firm named as responsible,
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
    onSuccess: (next) => onSaved(next, "Reminder email saved — recorded in the audit log"),
    onError: (failure) =>
      setError(
        failure instanceof ApiRequestError && Object.values(failure.fieldErrors).length > 0
          ? `${Object.values(failure.fieldErrors)[0]}.`
          : messageFor(failure),
      ),
  });
  const reset = useMutation({
    mutationFn: () => templateApi.resetRenewalTemplate(),
    onSuccess: (next) => onSaved(next, "Back to Uncava's wording"),
    onError: (failure) => setError(messageFor(failure)),
  });

  if (template.isError) {
    return (
      <div role="group" aria-label="Reminder email" className="mt-3 border-t border-u-border pt-3">
        <FormError message={`Reminder email: ${messageFor(template.error)}`} />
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

  const edited = saved.updatedByName ? `, edited ${formatInstantDate(saved.updatedAt)} by ${saved.updatedByName}` : "";
  const wording = saved.custom ? `Your own wording${edited}` : "Uncava's default wording";
  const summary = `Sent once, 30 days before all-roles consent ends · ${saved.custom ? `your own wording${edited}` : wording}`;
  const pending = save.isPending || reset.isPending;

  return (
    <div role="group" aria-label="Reminder email" className="mt-3 border-t border-u-border pt-3">
      <div className="flex flex-wrap items-center gap-2.5">
        <span className="min-w-0 flex-1">
          <span className="block text-note font-medium text-u-text">Reminder email</span>
          <span className="mt-0.5 block font-mono text-meta text-u-text3">{summary}</span>
        </span>
        <button type="button" onClick={startEditing} className="text-note font-medium text-u-accent hover:underline">
          Edit reminder email
        </button>
      </div>
      <Modal
        open={editing}
        onClose={() => setEditing(false)}
        dismissible={!pending}
        title="Reminder email"
        subtitle={wording}
        closeButton
        className="md:w-[880px]"
        footer={
          <div className="flex w-full flex-wrap items-center justify-end gap-2">
            <Button
              variant="ghost"
              className="me-auto"
              disabled={!saved.custom || save.isPending}
              loading={reset.isPending}
              onClick={() => reset.mutate()}
            >
              Reset to Uncava&apos;s wording
            </Button>
            <Button variant="secondary" disabled={pending} onClick={() => setEditing(false)}>
              Cancel
            </Button>
            <Button
              loading={save.isPending}
              disabled={unknown.length > 0 || !subject.trim() || !body.trim() || reset.isPending}
              onClick={() => save.mutate()}
            >
              Save wording
            </Button>
          </div>
        }
      >
        <FormError message={error} />
        <div className="grid gap-4 md:grid-cols-2">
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
                rows={14}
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
                Not a variable: {unknown.map((name) => `{{${name}}}`).join(", ")}. Use one of those offered.
              </p>
            )}
          </div>
          <div
            aria-label="Renewal preview"
            role="region"
            className="rounded-u-card border border-u-border bg-u-raised px-3.5 py-3 md:sticky md:top-0 md:self-start"
          >
            <div className="font-mono text-meta text-u-text3">From: {firmName} via Uncava</div>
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
              Always added: the Choose your answer button, how we use AI, your privacy notice and their rights, and the
              footer naming {firmName}.
            </p>
          </div>
        </div>
      </Modal>
    </div>
  );
}
