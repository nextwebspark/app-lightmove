import { useMutation } from "@tanstack/react-query";
import { Icon, ICONS } from "../../../../components/layout/Icon";
import { Button, Select, useToast } from "../../../../components/ui";
import { cn } from "../../../../lib/cn";
import { formatInstantDate, formatInstantDateTime, formatInstantTime } from "../../../../lib/datetime";
import { messageFor } from "../../../../lib/errorCodes";
import type { CandidatePrivacySettings } from "../../api/candidatePrivacyApi";
import * as poolApi from "../../api/poolApi";
import type { ConsentStanding, LawfulBasis, PersonConsent, PersonRecord } from "../../api/types";
import { LAWFUL_BASES, lawfulBasisLabel, noticeChannelLabel } from "../../lib/candidatePrivacy";
import {
  type ConsentTone,
  consentProofOf,
  consentRowOf,
  PERSONAL_PURPOSES,
  type PersonalPurpose,
} from "../../lib/consentPreview";
import { STANDING_CLASSES, STANDING_LABELS, standingLineOf } from "../../lib/consentStanding";
import { useWorkspaceVocabulary } from "../../../workspace/lib/vocabulary";

const DEFAULT = "default";

const PILL_TONES: Record<ConsentTone, string> = {
  idle: "bg-u-surface text-u-text3",
  asked: "bg-u-accent-tint text-u-accent",
  given: "bg-u-direct-tint text-u-direct",
  refused: "bg-u-offlimits-tint text-u-offlimits",
  ended: "bg-u-border text-u-text2",
};

/** The purposes the workspace offers, and any other this person was ever asked about. */
function rowPurposesOf(firm: CandidatePrivacySettings, consents: PersonConsent[]): PersonalPurpose[] {
  const offered = { keep_on_file: firm.keepOnFile, marketing: firm.marketing };
  return PERSONAL_PURPOSES.filter(
    (purpose) => offered[purpose] || consents.some((consent) => consent.purpose === purpose),
  );
}

/**
 * The per-position rows: a share with the client (#1267 phase 3) or a consent for the position (#1474) — a position this
 * person was asked about or answered for, or, while the workspace asks it, one they are on.
 */
function positionRowsOf(
  purpose: "share_with_client" | "mandate",
  offered: boolean,
  person: PersonRecord,
): { projectId: string; title: string; consent: PersonConsent | null }[] {
  const titles = new Map(person.positions.map((position) => [position.projectId, position.positionTitle ?? "Position"]));
  const asked = person.privacy.consents.filter((consent) => consent.purpose === purpose && consent.projectId);
  const projectIds = new Set(asked.map((consent) => consent.projectId as string));
  if (offered) person.positions.forEach((position) => projectIds.add(position.projectId));
  return [...projectIds].map((projectId) => ({
    projectId,
    title: titles.get(projectId) ?? "Position",
    consent: asked.find((consent) => consent.projectId === projectId) ?? null,
  }));
}

/**
 * The drawer's Privacy block (#923, `Candidates.dc.html`): the lawful basis the firm records for holding this person,
 * and whether they were told; in consent mode (#1267) where each purpose stands. Staff-only, as the whole drawer is; a
 * client seat never reads it.
 */
export function PersonPrivacySection({
  person,
  onChanged,
  onSendNotice,
  onMarkNotified,
  consentFirm,
  onAskConsent,
  onRecordConsent,
}: {
  person: PersonRecord;
  onChanged: (record: PersonRecord) => void;
  onSendNotice: () => void;
  onMarkNotified: () => void;
  /** The firm's settings while it asks for consent (#1267); absent in notices mode. */
  consentFirm?: CandidatePrivacySettings;
  onAskConsent?: () => void;
  onRecordConsent?: () => void;
}) {
  const vocabulary = useWorkspaceVocabulary();
  const toast = useToast();
  const privacy = person.privacy;
  const recording = useMutation({
    mutationFn: (basis: LawfulBasis | null) => poolApi.setLawfulBasis(person.personId, basis),
    onSuccess: (record) => {
      onChanged(record);
      toast.success("Lawful basis recorded");
    },
    onError: (error) => toast.error(messageFor(error)),
  });

  const notified = !!privacy.notifiedAt;
  const proofTime = (instant: string) => `${formatInstantDate(instant) ?? ""} ${formatInstantTime(instant) ?? ""}`.trim();

  return (
    <section aria-label="Privacy" className="mb-4 flex gap-3 rounded-u-card border border-u-border bg-u-raised p-3">
      <span className="grid size-7 flex-none place-items-center rounded-full bg-u-surface text-u-text3">
        <Icon d={ICONS.lock} size={14} />
      </span>
      <div className="min-w-0 flex-1">
        <div className="type-label mb-1.5 text-u-text3">Privacy</div>
        <label className="flex flex-wrap items-center gap-2">
          <span className="text-note text-u-text2">Lawful basis</span>
          <Select
            aria-label="Lawful basis"
            density="compact"
            className="w-auto"
            disabled={recording.isPending}
            value={privacy.basisIsDefault ? DEFAULT : privacy.lawfulBasis}
            onChange={(event) =>
              recording.mutate(event.target.value === DEFAULT ? null : (event.target.value as LawfulBasis))
            }
          >
            <option value={DEFAULT}>
              {privacy.basisIsDefault ? `${lawfulBasisLabel(privacy.lawfulBasis)} (workspace default)` : "Workspace default"}
            </option>
            {LAWFUL_BASES.map((basis) => (
              <option key={basis.value} value={basis.value}>
                {basis.label}
              </option>
            ))}
          </Select>
        </label>
        {!privacy.basisIsDefault && privacy.basisSetByName && (
          <div className="mt-1 font-mono text-meta text-u-text3">
            Recorded by {privacy.basisSetByName}
            {privacy.basisSetAt && ` · ${formatInstantDateTime(privacy.basisSetAt)}`}
          </div>
        )}
        <div className="mt-2.5 flex flex-wrap items-center gap-2">
          <span
            className={cn(
              "type-tag rounded px-1.5 py-0.5",
              notified ? "bg-u-direct-tint text-u-direct" : "bg-u-signal-tint text-u-signal",
            )}
          >
            {notified ? "Notified" : "Not notified"}
          </span>
          <span className="font-mono text-meta text-u-text3">
            {notified && privacy.noticeChannel
              ? `${formatInstantDate(privacy.notifiedAt)} · ${noticeChannelLabel(privacy.noticeChannel)}${
                  privacy.noticeVersion
                    ? ` · notice ${privacy.noticeVersion}${privacy.currentNoticeVersion && privacy.noticeVersion !== privacy.currentNoticeVersion ? " (older)" : ""}`
                    : ""
                }`
              : `On file since ${formatInstantDate(person.addedAt)}`}
          </span>
        </div>
        {!notified && (
          <div className="mt-2 flex flex-wrap gap-1.5">
            <Button variant="secondary" size="xs" onClick={onSendNotice}>
              <Icon d={ICONS.mail} size={12} />
              Send privacy notice
            </Button>
            <Button variant="secondary" size="xs" onClick={onMarkNotified}>
              Mark as notified
            </Button>
          </div>
        )}
        {consentFirm && (
          <div aria-label="Consent" role="group" className="mt-3 border-t border-u-border pt-2.5">
            <div className="type-label mb-1 text-u-text3">Consent</div>
            {privacy.standing && <StandingLine standing={privacy.standing} />}
            {privacy.consentWarning && (
              <p role="note" className="my-1.5 rounded-u-chip bg-u-signal-tint px-2 py-1.5 text-note text-u-text2">
                <b className="text-u-signal">No consent recorded.</b> Their lawful basis is Consent, but no consent to
                keep them on file or for a position is in force. Nothing is blocked: ask them, record their answer, or
                record another basis.
              </p>
            )}
            <ul className="flex flex-col">
              {rowPurposesOf(consentFirm, privacy.consents).map((purpose) => {
                const consent = privacy.consents.find((held) => held.purpose === purpose && !held.projectId) ?? null;
                const row = consentRowOf(purpose, consent, (instant) => formatInstantDate(instant) ?? "");
                const proof = consentProofOf(consent, proofTime, privacy.currentNoticeVersion);
                return (
                  <li key={purpose} className="flex items-start gap-2.5 py-1.5">
                    <span className="min-w-0 flex-1">
                      <span className="block text-note font-medium text-u-text">{row.label}</span>
                      <span className="mt-0.5 block font-mono text-meta text-u-text3">{row.line}</span>
                      {proof && <span className="mt-0.5 block font-mono text-meta text-u-text3">{proof}</span>}
                    </span>
                    <span className={cn("type-tag flex-none rounded px-1.5 py-0.5", PILL_TONES[row.tone])}>
                      {row.pill}
                    </span>
                  </li>
                );
              })}
              {positionRowsOf("mandate", false, person).map(({ projectId, title, consent }) => {
                const row = consentRowOf("mandate", consent, (instant) => formatInstantDate(instant) ?? "");
                const proof = consentProofOf(consent, proofTime, privacy.currentNoticeVersion);
                return (
                  <li key={`mandate-${projectId}`} className="flex items-start gap-2.5 py-1.5">
                    <span className="min-w-0 flex-1">
                      <span className="block truncate text-note font-medium text-u-text">Considered for: {title}</span>
                      <span className="mt-0.5 block font-mono text-meta text-u-text3">{row.line}</span>
                      {proof && <span className="mt-0.5 block font-mono text-meta text-u-text3">{proof}</span>}
                    </span>
                    <span className={cn("type-tag flex-none rounded px-1.5 py-0.5", PILL_TONES[row.tone])}>
                      {row.pill}
                    </span>
                  </li>
                );
              })}
              {positionRowsOf("share_with_client", consentFirm.shareWithClient, person).map(({ projectId, title, consent }) => {
                const row = consentRowOf("share_with_client", consent, (instant) => formatInstantDate(instant) ?? "");
                return (
                  <li key={projectId} className="flex items-start gap-2.5 py-1.5">
                    <span className="min-w-0 flex-1">
                      <span className="block truncate text-note font-medium text-u-text">
                        Share with {vocabulary.unitLower}: {title}
                      </span>
                      <span className="mt-0.5 block font-mono text-meta text-u-text3">{row.line}</span>
                    </span>
                    <span className={cn("type-tag flex-none rounded px-1.5 py-0.5", PILL_TONES[row.tone])}>
                      {row.pill}
                    </span>
                  </li>
                );
              })}
            </ul>
            <div className="mt-1.5 flex flex-wrap gap-1.5">
              <Button variant="secondary" size="xs" onClick={onAskConsent}>
                <Icon d={ICONS.shield} size={12} />
                Ask for consent
              </Button>
              <Button variant="secondary" size="xs" onClick={onRecordConsent}>
                Record an answer
              </Button>
            </div>
          </div>
        )}
      </div>
    </section>
  );
}

/** The person's consent colour and when the retention review lists them (#1475). */
function StandingLine({ standing }: { standing: ConsentStanding }) {
  return (
    <div className="my-1 flex flex-wrap items-center gap-2">
      <span
        className={cn(
          "type-tag inline-flex flex-none items-center gap-1.5 rounded-full px-2 py-0.5",
          STANDING_CLASSES[standing.tone],
        )}
      >
        <span aria-hidden="true" className="size-1.5 rounded-full bg-current" />
        {STANDING_LABELS[standing.tone]}
      </span>
      <span className="min-w-0 flex-1 font-mono text-meta text-u-text3">
        {standingLineOf(standing, (instant) => formatInstantDate(instant) ?? "")}
      </span>
    </div>
  );
}
