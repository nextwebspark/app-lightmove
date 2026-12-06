import { useMutation, useQueryClient } from "@tanstack/react-query";
import { useState, type ReactNode } from "react";
import { ArchivedPill, Avatar, Button, Input, StagePill, useToast } from "../../../components/ui";
import { ConfirmDialog } from "../../../components/ui/ConfirmDialog";
import { DrawerSection } from "../../../components/ui/DetailList";
import { isValidEmail } from "../../../lib/email";
import { codeOf, messageFor } from "../../../lib/errorCodes";
import type { HiringPersona } from "../../workspace/api/types";
import { PersonaFields } from "../../workspace/components/PersonaFields";
import { useWorkspaceVocabulary } from "../../workspace/lib/vocabulary";
import * as clientsApi from "../api/clientsApi";
import type { ClientDetail, ClientMandate, ClientRepresentative } from "../api/types";
import { unitsWording } from "../wording";

/** The parts of a client record both drawers draw: its people, its positions, and the drawer's foot. */

export function ClientPositions({
  client,
  onOpenMandate,
}: {
  client: ClientDetail;
  onOpenMandate: (mandateId: string) => void;
}) {
  const vocabulary = useWorkspaceVocabulary();
  const live = client.mandates.filter((mandate) => !mandate.archivedAt);
  const archived = client.mandates.filter((mandate) => mandate.archivedAt);
  return (
    <>
      <SectionLabel className="mt-[18px]">Open positions</SectionLabel>
      {live.length === 0 ? (
        <p className="py-2 font-mono text-[12px] text-u-text3">
          {archived.length > 0 || client.archivedAt
            ? unitsWording.text("clientRecordParts.noOpenPositions")
            : unitsWording.text("clientRecordParts.noPositionsYetOpenOne", { unitLower: vocabulary.unitLower })}
        </p>
      ) : (
        live.map((mandate) => <MandateRow key={mandate.id} mandate={mandate} onOpen={onOpenMandate} />)
      )}
      {archived.length > 0 && (
        <>
          <SectionLabel className="mt-[18px]">Archived positions</SectionLabel>
          {archived.map((mandate) => (
            <MandateRow key={mandate.id} mandate={mandate} onOpen={onOpenMandate} />
          ))}
        </>
      )}
    </>
  );
}

function MandateRow({ mandate, onOpen }: { mandate: ClientMandate; onOpen: (mandateId: string) => void }) {
  return (
    <button
      type="button"
      onClick={() => onOpen(mandate.id)}
      className="flex w-full items-center gap-2.5 rounded-[7px] px-2 py-2 text-left hover:bg-u-raised"
    >
      <span className="min-w-0 flex-1">
        <span className="block truncate text-[13px] font-medium text-u-text">{mandate.positionTitle}</span>
        <span className="block font-mono text-[11px] text-u-text3">Lead · {mandate.leadName ?? "—"}</span>
      </span>
      {mandate.archivedAt ? <ArchivedPill /> : <StagePill stage={mandate.stage} />}
      <span className="text-u-text3">›</span>
    </button>
  );
}

/** The persona the assistant reads for this record's positions: an agency client's, or an in-house business unit's. */
export function ClientPersonaSection({
  client,
  hint,
  summaryPlaceholder,
}: {
  client: ClientDetail;
  hint: string;
  summaryPlaceholder: string;
}) {
  const queryClient = useQueryClient();
  const toast = useToast();
  const vocabulary = useWorkspaceVocabulary();
  const [draft, setDraft] = useState<HiringPersona>(client.persona);

  const save = useMutation({
    mutationFn: () => clientsApi.updateClientPersona(client.id, draft),
    onSuccess: (updated) => {
      queryClient.setQueryData(clientsApi.clientKey(client.id), updated);
      setDraft(updated.persona);
      toast(unitsWording.text("clientRecordParts.personaSavedToast", { unit: vocabulary.unit }));
    },
    onError: (error) => toast.error(messageFor(error)),
  });

  return (
    <DrawerSection title={`${vocabulary.unit} persona`}>
      <p className="-mt-1 mb-3 font-mono text-meta text-u-text3">{hint}</p>
      <PersonaFields
        value={draft}
        onChange={setDraft}
        idPrefix={`client-${client.id}-persona`}
        summaryPlaceholder={summaryPlaceholder}
      />
      <div className="flex justify-end">
        <Button loading={save.isPending} onClick={() => save.mutate()}>
          Save persona
        </Button>
      </div>
    </DrawerSection>
  );
}

export function Representatives({ client }: { client: ClientDetail }) {
  const queryClient = useQueryClient();
  const toast = useToast();
  const vocabulary = useWorkspaceVocabulary();
  const [open, setOpen] = useState(false);
  const [fullName, setFullName] = useState("");
  const [position, setPosition] = useState("");
  const [email, setEmail] = useState("");
  const [error, setError] = useState<string | null>(null);

  const invite = useMutation({
    mutationFn: () =>
      clientsApi.inviteRepresentative(client.id, {
        fullName: fullName.trim(),
        position: position.trim(),
        email: email.trim(),
      }),
    onSuccess: () => {
      void queryClient.invalidateQueries({ queryKey: clientsApi.clientKey(client.id) });
      void queryClient.invalidateQueries({ queryKey: clientsApi.CLIENTS_KEY });
      toast(unitsWording.text("clientRecordParts.inviteSentToToast", { email: email.trim() }));
      setFullName("");
      setPosition("");
      setEmail("");
      setOpen(false);
    },
    onError: (mutationError) => setError(messageFor(mutationError)),
  });

  const submit = () => {
    setError(null);
    // All three move together, matching the New-client modal and the mockup's repDraftValid.
    if (!fullName.trim() || !position.trim() || !email.trim()) {
      setError(unitsWording.text("clientRecordParts.nameTitleAndWorkEmail"));
      return;
    }
    if (!isValidEmail(email)) {
      setError(unitsWording.text("clientRecordParts.enterAValidWorkEmail"));
      return;
    }
    invite.mutate();
  };

  return (
    <>
      <div className="mb-2 mt-[18px] flex items-center justify-between">
        <SectionLabel>{vocabulary.contacts}</SectionLabel>
        {!open && (
          <button
            type="button"
            onClick={() => setOpen(true)}
            className="font-mono text-[11px] text-u-accent hover:underline"
          >
            Invite
          </button>
        )}
      </div>

      {client.representatives.length === 0 && !open && (
        <p className="py-1 font-mono text-[12px] text-u-text3">
          {unitsWording.text("clientRecordParts.noContactsYetInviteOne", {
            contactsLower: vocabulary.contactsLower,
          })}
        </p>
      )}

      {client.representatives.map((rep) => (
        <RepRow key={rep.id} clientId={client.id} rep={rep} />
      ))}

      {open && (
        <div className="mt-2 rounded-lg border border-u-border bg-u-raised p-3.5">
          {error && <p className="mb-2 font-mono text-[11px] text-u-offlimits">{error}</p>}
          <DrawerField label="Full name">
            <Input value={fullName} onChange={(event) => setFullName(event.target.value)} placeholder="e.g. Farah Nasser" />
          </DrawerField>
          <DrawerField label="Title">
            <Input value={position} onChange={(event) => setPosition(event.target.value)} placeholder="e.g. Engineering Director" />
          </DrawerField>
          <DrawerField label="Work email">
            <Input type="email" value={email} onChange={(event) => setEmail(event.target.value)} placeholder="name@company.com" />
          </DrawerField>
          <div className="flex justify-end gap-2">
            <Button variant="secondary" onClick={() => setOpen(false)}>
              Cancel
            </Button>
            <Button loading={invite.isPending} onClick={submit}>
              Send invite
            </Button>
          </div>
        </div>
      )}
    </>
  );
}

const REP_BADGE: Record<ClientRepresentative["status"], { label: string; className: string }> = {
  ACTIVE: { label: "Active", className: "text-u-direct bg-u-direct-tint" },
  INVITED: { label: "Invited", className: "text-u-accent bg-u-accent-tint" },
};

/**
 * One contact. An invited one can be sent a fresh link or have the invitation cancelled — a mistyped address
 * would otherwise stay live for the link's whole lifetime — and says when its link lapsed or its email bounced.
 */
function RepRow({ clientId, rep }: { clientId: string; rep: ClientRepresentative }) {
  const queryClient = useQueryClient();
  const toast = useToast();
  const vocabulary = useWorkspaceVocabulary();
  const [confirmingCancel, setConfirmingCancel] = useState(false);
  const badge = REP_BADGE[rep.status];

  const settle = () => {
    void queryClient.invalidateQueries({ queryKey: clientsApi.clientKey(clientId) });
    void queryClient.invalidateQueries({ queryKey: clientsApi.CLIENTS_KEY });
  };
  // Accepted or cancelled by a colleague meanwhile: re-read rather than leave a button that fails every time.
  const settleIfGone = (error: unknown) => {
    if (codeOf(error) === "NOT_FOUND") {
      setConfirmingCancel(false);
      settle();
    }
  };
  const resend = useMutation({
    mutationFn: () => clientsApi.resendRepresentativeInvitation(clientId, rep.id),
    onSuccess: () => {
      settle();
      toast.success(unitsWording.text("clientRecordParts.invitationReSentToToast", { email: rep.email }));
    },
    onError: (error) => {
      toast.error(messageFor(error));
      settleIfGone(error);
    },
  });
  const cancel = useMutation({
    mutationFn: () => clientsApi.cancelRepresentativeInvitation(clientId, rep.id),
    onSuccess: () => {
      setConfirmingCancel(false);
      settle();
      toast.success(unitsWording.text("clientRecordParts.invitationCancelledToast"));
    },
    onError: (error) => {
      toast.error(messageFor(error));
      settleIfGone(error);
    },
  });
  const busy = resend.isPending || cancel.isPending;
  const warning = rep.emailFailed ? "email didn't send, resend it"
    : rep.invitationExpired ? "link expired, resend to renew" : null;

  return (
    <div className="py-1.5">
      <div className="flex items-center gap-2.5">
        <Avatar id={rep.id} name={rep.fullName} />
        <div className="min-w-0 flex-1">
          <div className="truncate text-[13px]">{rep.fullName}</div>
          <div className="truncate font-mono text-[11px] text-u-text3">
            {[rep.position, rep.email].filter(Boolean).join(" · ")}
          </div>
        </div>
        <span
          className={`rounded-md px-1.5 py-0.5 font-mono text-[9.5px] font-semibold uppercase tracking-[0.08em] ${badge.className}`}
        >
          {badge.label}
        </span>
      </div>
      {rep.status === "INVITED" && (
        <div className="mt-1 flex flex-wrap items-center gap-x-3 ps-[38px] font-mono text-meta">
          {warning && <span className="text-u-offlimits">{warning}</span>}
          <button
            type="button"
            disabled={busy}
            onClick={() => resend.mutate()}
            className="text-u-accent hover:underline disabled:opacity-50"
          >
            {resend.isPending ? "Resending…" : "Resend invite"}
          </button>
          <button
            type="button"
            disabled={busy}
            onClick={() => setConfirmingCancel(true)}
            className="text-u-text3 hover:text-u-offlimits hover:underline disabled:opacity-50"
          >
            Cancel invite
          </button>
        </div>
      )}
      <ConfirmDialog
        open={confirmingCancel}
        title="Cancel this invitation?"
        confirmLabel="Cancel invitation"
        cancelLabel="Keep it"
        pending={cancel.isPending}
        onConfirm={() => cancel.mutate()}
        onClose={() => setConfirmingCancel(false)}
      >
        <p>
          {unitsWording.text("clientRecordParts.theLinkSentToStops", {
            email: rep.email,
            contactLower: vocabulary.contactLower,
          })}
        </p>
      </ConfirmDialog>
    </div>
  );
}

export function SectionLabel({ children, className = "" }: { children: string; className?: string }) {
  return (
    <div className={`mb-2 font-mono text-[10px] font-semibold uppercase tracking-[0.14em] text-u-text3 ${className}`}>
      {children}
    </div>
  );
}

const FIELD_LABEL = "mb-1 block font-mono text-[10px] font-semibold uppercase tracking-[0.12em] text-u-text3";

/** A field whose control is not one input — the note editor — so it is named by `aria-label`, not wrapped in a label. */
export function DrawerFieldGroup({ label, children }: { label: string; children: ReactNode }) {
  return (
    <div className="mb-3">
      <span className={FIELD_LABEL}>{label}</span>
      {children}
    </div>
  );
}

export function DrawerField({ label, children }: { label: string; children: ReactNode }) {
  return (
    <label className="mb-3 block">
      <span className={FIELD_LABEL}>{label}</span>
      {children}
    </label>
  );
}
