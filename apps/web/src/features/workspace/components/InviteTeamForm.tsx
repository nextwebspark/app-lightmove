import { useId, useRef, useState, type ClipboardEvent, type ReactNode } from "react";
import { Button, FormError, Input, Select, useToast } from "../../../components/ui";
import { titleCase } from "../../../lib/format";
import type { InviteRequest, WorkspaceRole } from "../../auth/api/types";
import { INVITE_ROLES, inviteSchema } from "../../auth/schemas";
import type { InviteOutcome } from "../api/workspaceApi";
import { messageFor } from "../../../lib/errorCodes";
import { undeliveredInvitationsMessage } from "../lib/invitationDelivery";
import { workspaceWording } from "../wording";

interface InviteRow {
  id: number;
  email: string;
  role: WorkspaceRole;
}

/**
 * "Invite your team" — the second stage of the New workspace modal (the signup wizard no longer asks it).
 * Rows of address + role, validated before anything is sent, and skippable: blank rows are an empty
 * form, not an error, and "Skip for now" sends nothing at all.
 *
 * People invited here skip any approval: an admin naming a colleague *is* the decision, made up front.
 */
export function InviteTeamForm({
  subtitle,
  submit,
  onDone,
  onSkip,
  before,
}: {
  subtitle: string;
  submit: (invites: InviteRequest[]) => Promise<InviteOutcome>;
  /** After the invitations went out, or when there were none to send. */
  onDone: () => Promise<void> | void;
  onSkip: () => void;
  /** Rendered beside the finish button — the wizard's Back. */
  before?: (submitting: boolean) => ReactNode;
}) {
  const [rows, setRows] = useState<InviteRow[]>([
    { id: 1, email: "", role: "MEMBER" },
    { id: 2, email: "", role: "MEMBER" },
  ]);
  const nextId = useRef(3);
  const roleHelpId = useId();
  const [pasteNote, setPasteNote] = useState("");
  const [submitting, setSubmitting] = useState(false);
  const [error, setError] = useState<string | null>(null);
  const [rowErrors, setRowErrors] = useState<Map<number, string>>(new Map());
  const toast = useToast();

  const update = (id: number, patch: Partial<InviteRow>) => {
    setRows((current) => current.map((row) => (row.id === id ? { ...row, ...patch } : row)));
    // Clear the complaint as soon as they start fixing it, rather than making them submit to find out.
    setRowErrors((current) => {
      if (!current.has(id)) return current;
      const next = new Map(current);
      next.delete(id);
      return next;
    });
  };

  const addRow = () => setRows((current) => [...current, { id: nextId.current++, email: "", role: "MEMBER" }]);

  const removeRow = (id: number) => setRows((current) => current.filter((row) => row.id !== id));

  const handlePaste = (id: number, event: ClipboardEvent<HTMLInputElement>) => {
    const at = rows.findIndex((row) => row.id === id);
    const addresses = addressesIn(event.clipboardData.getData("text"));
    if (at < 0 || addresses.length < 2) return;
    event.preventDefault();

    const into = rows[at];
    const keepsTyped = into.email.trim() !== "";
    const held = new Set(
      rows.filter((row) => row.id !== id || keepsTyped).map((row) => row.email.trim().toLowerCase()),
    );
    const fresh = addresses.filter((email) => {
      const key = email.toLowerCase();
      if (held.has(key)) return false;
      held.add(key);
      return true;
    });
    const pasted = fresh.map((email, index) => ({
      id: index === 0 && !keepsTyped ? into.id : nextId.current++,
      email,
      role: into.role,
    }));
    const after = rows.slice(at + 1);
    // The blank rows after a pasted list make way, so the form does not end with empties to skip past.
    const dropped = new Set(after.filter((row) => row.email.trim() === "").map((row) => row.id));

    // A paste that brought nothing new leaves the row it landed in, so the form never runs out of rows.
    const keepsInto = keepsTyped || pasted.length === 0;
    setRows([...rows.slice(0, keepsInto ? at + 1 : at), ...pasted, ...after.filter((row) => !dropped.has(row.id))]);
    setRowErrors((current) => new Map([...current].filter(([rowId]) => rowId !== into.id && !dropped.has(rowId))));
    const repeats = addresses.length - pasted.length;
    const note =
      pasted.length === 0
        ? workspaceWording.text("inviteTeamForm.noNewAddressesTheyreAll")
        : `${pasted.length} ${pasted.length === 1 ? "address" : "addresses"} added` +
          (repeats > 0 ? `, ${repeats} already listed` : "");
    // Cleared first, so the same words twice in a row are still announced twice.
    setPasteNote("");
    requestAnimationFrame(() => setPasteNote(note));
  };

  const filledCount = rows.filter((row) => row.email.trim() !== "").length;
  const finishLabel =
    filledCount === 0 ? "Finish" : `Send ${filledCount} ${filledCount === 1 ? "invite" : "invites"} & finish`;

  const finish = async () => {
    // A typo'd address is not a harmless mistake here: the invitation is sent, the colleague never
    // receives it, and the admin has no way of knowing. So the rule in `inviteSchema` runs first.
    const parsed = inviteSchema.safeParse({ invites: rows });
    if (!parsed.success) {
      const failures = new Map<number, string>();
      for (const issue of parsed.error.issues) {
        const index = issue.path[1];
        if (typeof index === "number") {
          failures.set(rows[index].id, issue.message);
        }
      }
      setRowErrors(failures);
      return;
    }
    setRowErrors(new Map());

    // Blank rows are just an empty form, not an error. The mockup starts with two of them, and
    // refusing to continue because the user did not fill them in would be absurd.
    const filled = rows
      .filter((row) => row.email.trim() !== "")
      .map((row) => ({ email: row.email.trim(), role: row.role }));

    if (filled.length === 0) {
      await onDone();
      return;
    }

    setSubmitting(true);
    setError(null);
    try {
      const { sent, notDelivered } = await submit(filled);
      // The server skips anyone already on the team; said here, or the button's count is the last word.
      const skipped = filled.length - sent;
      if (skipped > 0) {
        toast(
          skipped === 1
            ? workspaceWording.text("inviteTeamForm.onePersonWasAlreadyAMemberToast")
            : workspaceWording.text("inviteTeamForm.peopleWereAlreadyAMemberToast", { skipped }),
        );
      }
      if (notDelivered.length > 0) {
        toast.error(undeliveredInvitationsMessage(notDelivered));
      }
      await onDone();
    } catch (err) {
      setError(messageFor(err));
      setSubmitting(false);
    }
  };

  return (
    <>
      <h1 className="text-[19px] font-semibold leading-tight">Invite your team</h1>
      <p className="mb-6 mt-1 font-mono text-xs text-u-text3">{subtitle}</p>

      <FormError message={error} />

      <div className="mb-3 flex flex-col gap-2">
        {rows.map((row) => (
          <div key={row.id} className="flex flex-wrap items-center gap-2">
            <Input
              type="email"
              value={row.email}
              onChange={(event) => update(row.id, { email: event.target.value })}
              onPaste={(event) => handlePaste(row.id, event)}
              placeholder="colleague@firm.com"
              aria-label="Colleague's email"
              invalid={rowErrors.has(row.id)}
              className="min-w-0 flex-1"
            />

            <Select
              value={row.role}
              onChange={(event) => update(row.id, { role: event.target.value as WorkspaceRole })}
              aria-label="Role"
              aria-describedby={roleHelpId}
              className="w-[104px] shrink-0 sm:w-[130px]"
            >
              {INVITE_ROLES.map((role) => (
                <option key={role} value={role}>
                  {titleCase(role)}
                </option>
              ))}
            </Select>

            <button
              type="button"
              onClick={() => removeRow(row.id)}
              disabled={rows.length === 1}
              aria-label={`Remove ${row.email || "this invite"}`}
              className="shrink-0 rounded-md p-1.5 text-u-text3 outline-none transition hover:text-u-offlimits focus-visible:ring-2 focus-visible:ring-u-accent disabled:opacity-30 disabled:hover:text-u-text3"
            >
              ✕
            </button>

            {rowErrors.has(row.id) && (
              <span className="w-full font-mono text-meta text-u-offlimits">{rowErrors.get(row.id)}</span>
            )}
          </div>
        ))}
      </div>

      <button
        type="button"
        onClick={addRow}
        className="mb-5 inline-flex items-center gap-1.5 text-[12.5px] font-medium text-u-accent hover:underline"
      >
        <svg
          width="13"
          height="13"
          viewBox="0 0 24 24"
          fill="none"
          stroke="currentColor"
          strokeWidth="2.4"
          aria-hidden="true"
        >
          <path d="M12 5v14M5 12h14" />
        </svg>
        Add another
      </button>

      <p role="status" className="sr-only">
        {pasteNote}
      </p>

      <div className="mb-5 rounded-u-chip border border-u-border bg-u-raised px-3.5 py-3 text-note">
        <dl id={roleHelpId} className="flex flex-col gap-1.5">
          {INVITE_ROLES.map((role) => (
            <div key={role} className="flex gap-2">
              <dt className="w-[52px] flex-none font-medium text-u-text">{titleCase(role)}</dt>
              <dd className="text-u-text2">{ROLE_DESCRIPTIONS[role]}</dd>
            </div>
          ))}
        </dl>
        <p className="mt-2 text-u-text3">{workspaceWording.text("inviteTeamForm.whoeverCreatesAPositionLeads")}</p>
      </div>

      <div className="flex items-center gap-2.5">
        {before?.(submitting)}
        <Button onClick={finish} loading={submitting} className="flex-1">
          {finishLabel}
        </Button>
      </div>

      <button
        type="button"
        onClick={onSkip}
        className="mt-4 w-full text-center text-[12.5px] font-medium text-u-text3 hover:text-u-text2 hover:underline"
      >
        Skip for now
      </button>
    </>
  );
}

const ROLE_DESCRIPTIONS: Record<(typeof INVITE_ROLES)[number], string> = {
  MEMBER: "Sees every position; works on the ones they're added to.",
  ADMIN: "Also opens any position, and manages the team, billing, templates, integrations and settings.",
};

/** The addresses in pasted text — "a@x.com, b@x.com", one per line, or "Name <a@x.com>" as a mail client copies them. */
export function addressesIn(text: string): string[] {
  return (text.match(/[^\s<>,;"()]+@[^\s<>,;"()]+/g) ?? []).map((match) =>
    match.replace(/^'+|'+$/g, "").replace(/^mailto:/i, "").replace(/\.+$/, ""),
  );
}
