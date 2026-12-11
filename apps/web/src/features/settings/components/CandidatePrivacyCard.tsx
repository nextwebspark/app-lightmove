import { useMutation, useQueryClient } from "@tanstack/react-query";
import { type ReactNode, useId, useState } from "react";
import { Icon, ICONS } from "../../../components/layout/Icon";
import { Button, Field, Input, Select, Toggle, useToast } from "../../../components/ui";
import { ApiRequestError } from "../../../lib/apiClient";
import { cn } from "../../../lib/cn";
import { messageFor } from "../../../lib/errorCodes";
import { dataRetentionDocsUrl } from "../../../lib/links";
import * as candidatePrivacyApi from "../../candidates/api/candidatePrivacyApi";
import * as shareConsentApi from "../../candidates/api/shareConsentApi";
import type {
  CandidatePrivacySettings,
  CandidatePrivacySettingsChange,
  KeepOnFileMonths,
  PrivacyJurisdiction,
} from "../../candidates/api/candidatePrivacyApi";
import type { LawfulBasis } from "../../candidates/api/types";
import { LAWFUL_BASES } from "../../candidates/lib/candidatePrivacy";
import { NoticeVersionsBlock } from "./NoticeVersionsBlock";
import { RenewalEmailBlock } from "./RenewalEmailBlock";
import { CONTACT_LOOKUP_CONFIG_KEY } from "../../contactlookup/api/contactLookupApi";
import { SettingsCard } from "./SettingsCard";

type Errors = Partial<Record<"privacyContactEmail" | "noticeUrl", string>>;

const KEEP_MONTHS: readonly KeepOnFileMonths[] = [12, 24, 36];

const JURISDICTIONS: readonly { value: PrivacyJurisdiction; label: string }[] = [
  { value: "uae", label: "United Arab Emirates (onshore)" },
  { value: "uae_difc", label: "UAE: Dubai International Financial Centre" },
  { value: "uae_adgm", label: "UAE: Abu Dhabi Global Market" },
  { value: "eu", label: "European Union" },
  { value: "uk", label: "United Kingdom" },
  { value: "ksa", label: "Saudi Arabia" },
  { value: "qatar", label: "Qatar" },
  { value: "other", label: "Somewhere else" },
];

const UAE_JURISDICTIONS: readonly PrivacyJurisdiction[] = ["uae", "uae_difc", "uae_adgm"];

const EMAIL = /^[^@\s]+@[^@\s]+\.[^@\s]+$/;
const HTTPS_LINK = /^https:\/\/\S+\.\S+/i;

/** What the card holds; a jurisdiction that requires consent is drawn tracking it even should the row say otherwise. */
function draftOf(saved: CandidatePrivacySettings): CandidatePrivacySettingsChange {
  return {
    controllerName: saved.controllerName ?? "",
    privacyContactEmail: saved.privacyContactEmail ?? "",
    noticeUrl: saved.noticeUrl ?? "",
    defaultLawfulBasis: saved.defaultLawfulBasis,
    privacyMode: saved.privacyMode,
    trackConsent: saved.trackConsent || saved.consentRequired,
    keepOnFile: saved.keepOnFile,
    keepOnFileMonths: saved.keepOnFileMonths,
    shareWithClient: saved.shareWithClient,
    marketing: saved.marketing,
    renewalDaysBefore: saved.renewalDaysBefore,
    jurisdiction: saved.jurisdiction,
  };
}

/** Which jurisdictions require consent is the deployment's list, so only a UAE one is named. */
function trackHintOf(
  jurisdiction: PrivacyJurisdiction | null,
  required: boolean,
  ready: boolean,
  tracking: boolean,
): string {
  if (required) {
    return jurisdiction !== null && UAE_JURISDICTIONS.includes(jurisdiction)
      ? "Required in the UAE, so it stays on."
      : "Required in your jurisdiction, so it stays on.";
  }
  if (!ready) return "Save your firm's details first.";
  return tracking
    ? "Turning it off hides every consent chip, mark and filter. Answers already recorded are kept."
    : "Privacy notices still go with every first email.";
}

function timingLineOf(months: KeepOnFileMonths): string {
  return (
    `Consent for all roles lasts ${months} months from their last yes; for one role, while it is open and 12 months ` +
    "after. We ask again 30 days before all-roles consent ends."
  );
}

function errorsOf(draft: CandidatePrivacySettingsChange, linkRequired: boolean): Errors {
  const errors: Errors = {};
  if (draft.privacyContactEmail.trim() && !EMAIL.test(draft.privacyContactEmail.trim())) {
    errors.privacyContactEmail = "Enter an email address";
  }
  if ((linkRequired || draft.noticeUrl.trim()) && !HTTPS_LINK.test(draft.noticeUrl.trim())) {
    errors.noticeUrl = "Enter a link starting with https://";
  }
  return errors;
}

/**
 * Settings → Data & retention → Candidate privacy (#923, `SettingsDataRetention.dc.html`): the firm as controller of the
 * people it holds. Every privacy notice and outreach email names it and links its notice: Uncava's standard one in its
 * name (V285) until it links its own, where the deployment offers it, so only the legal name and privacy contact hold
 * notices back; without it the firm's own link is needed too. Track consent (V280) records each person's answer; all
 * roles lasts the months chosen.
 */
export function CandidatePrivacyCard({ saved }: { saved: CandidatePrivacySettings }) {
  const queryClient = useQueryClient();
  const toast = useToast();
  const [draft, setDraft] = useState(() => draftOf(saved));
  const [usesOwnNotice, setUsesOwnNotice] = useState(!saved.usesStandardNotice);
  const [errors, setErrors] = useState<Errors>({});
  // A published version is the firm's own notice for good (#1474): its link changes only by publishing another.
  const noticeLocked = !!saved.noticeVersion;
  const offersStandardNotice = !!saved.standardNoticeUrl;

  // B13: a jurisdiction that requires consent holds the switch on, whether or not the details are saved yet. The
  // default basis stays the firm's own: tracking consent asks people, it never tells them their details rest on one.
  const consentRequired = draft.jurisdiction !== null && saved.consentRequiredJurisdictions.includes(draft.jurisdiction);
  const trackLocked = consentRequired || !saved.readyForNotices;
  const tracking = consentRequired || (saved.readyForNotices && !!draft.trackConsent);

  const register = useMutation({
    mutationFn: () => shareConsentApi.saveConsentRegister(),
    onSuccess: () => toast.success("Downloading the consent register as a CSV — recorded in the audit log"),
    onError: (error) => toast.error(messageFor(error)),
  });
  const save = useMutation({
    // The switch drawn, not the draft's: a locked control must never send what it does not show.
    mutationFn: () =>
      candidatePrivacyApi.putCandidatePrivacy({
        ...draft,
        noticeUrl: usesOwnNotice ? draft.noticeUrl : "",
        trackConsent: tracking,
        privacyMode: tracking ? "consent" : "notices",
      }),
    onSuccess: (next) => {
      queryClient.setQueryData(candidatePrivacyApi.CANDIDATE_PRIVACY_KEY, next);
      // The jurisdiction also decides whether contact lookup is held off (#1480).
      void queryClient.invalidateQueries({ queryKey: CONTACT_LOOKUP_CONFIG_KEY });
      setDraft(draftOf(next));
      setUsesOwnNotice(!next.usesStandardNotice);
      toast("Candidate privacy saved");
    },
    onError: (error) => {
      const fields: Partial<Record<string, string>> = error instanceof ApiRequestError ? error.fieldErrors : {};
      if (fields.privacyContactEmail || fields.noticeUrl) {
        setErrors({ privacyContactEmail: fields.privacyContactEmail, noticeUrl: fields.noticeUrl });
        return;
      }
      toast.error(messageFor(error));
    },
  });

  const unchanged =
    JSON.stringify(draft) === JSON.stringify(draftOf(saved)) && usesOwnNotice === !saved.usesStandardNotice;
  const set = <K extends keyof CandidatePrivacySettingsChange>(key: K, value: CandidatePrivacySettingsChange[K]) => {
    setDraft((current) => ({ ...current, [key]: value }));
    setErrors((current) => ({ ...current, [key]: undefined }));
  };
  const handleJurisdiction = (next: PrivacyJurisdiction) => {
    const requires = saved.consentRequiredJurisdictions.includes(next);
    setDraft((current) => ({
      ...current,
      jurisdiction: next,
      trackConsent: requires || (saved.readyForNotices && !!current.trackConsent),
    }));
  };

  const handleNoticeChoice = (own: boolean) => {
    setUsesOwnNotice(own);
    setErrors((current) => ({ ...current, noticeUrl: undefined }));
  };

  const handleSave = () => {
    const found = errorsOf(draft, offersStandardNotice && usesOwnNotice);
    if (Object.keys(found).length > 0) {
      setErrors(found);
      return;
    }
    save.mutate();
  };

  return (
    <SettingsCard
      title="Candidate privacy"
      description="Who answers for the people you hold, and what they are told."
      learnMoreHref={dataRetentionDocsUrl("candidate-privacy")}
      footerAction={
        <Button type="button" size="md" loading={save.isPending} disabled={unchanged} onClick={handleSave}>
          Save changes
        </Button>
      }
    >
      {!saved.readyForNotices && (
        <p className="mt-3.5 flex max-w-[680px] items-center gap-2 rounded-u-chip bg-u-signal-tint px-3 py-2 text-note font-medium text-u-signal">
          <Icon d={ICONS.info} size={15} className="flex-none" />
          {offersStandardNotice
            ? "Add your firm's legal name and privacy contact to send privacy notices."
            : "Add your firm's legal name, privacy contact and notice link to send privacy notices."}
        </p>
      )}
      <div className="mt-3.5 grid max-w-[680px] gap-x-4 md:grid-cols-2">
        <Field label="Jurisdiction">
          <Select
            density="compact"
            value={draft.jurisdiction ?? ""}
            onChange={(event) => handleJurisdiction(event.target.value as PrivacyJurisdiction)}
          >
            {draft.jurisdiction === null && (
              <option value="" disabled>
                Choose where you're regulated
              </option>
            )}
            {JURISDICTIONS.map((jurisdiction) => (
              <option key={jurisdiction.value} value={jurisdiction.value}>
                {jurisdiction.label}
              </option>
            ))}
          </Select>
        </Field>
        <Field label="Default lawful basis">
          <Select
            density="compact"
            value={draft.defaultLawfulBasis}
            onChange={(event) => set("defaultLawfulBasis", event.target.value as LawfulBasis)}
          >
            {LAWFUL_BASES.map((basis) => (
              <option key={basis.value} value={basis.value}>
                {basis.label}
              </option>
            ))}
          </Select>
        </Field>
        <Field label="Firm's legal name">
          <Input
            value={draft.controllerName}
            maxLength={200}
            placeholder="Meridian Search Partners FZ-LLC"
            onChange={(event) => set("controllerName", event.target.value)}
          />
        </Field>
        <Field label="Privacy contact email" error={errors.privacyContactEmail}>
          <Input
            type="email"
            value={draft.privacyContactEmail}
            maxLength={320}
            placeholder="privacy@yourfirm.com"
            invalid={!!errors.privacyContactEmail}
            onChange={(event) => set("privacyContactEmail", event.target.value)}
          />
        </Field>
        {offersStandardNotice ? (
          <fieldset className="mb-3.5 min-w-0 md:col-span-2">
            <legend className="mb-1.5 block type-micro-label font-mono text-u-text3">Privacy notice</legend>
            <div className="grid gap-2">
              <NoticeOption
                label="Uncava's standard notice"
                description="Written for executive search, in your firm's name, from the details on this card."
                checked={!usesOwnNotice}
                disabled={noticeLocked}
                onSelect={() => handleNoticeChoice(false)}
                aside={
                  saved.standardNoticeUrl && (
                    <a
                      href={saved.standardNoticeUrl}
                      target="_blank"
                      rel="noreferrer"
                      className="inline-flex flex-none items-center gap-1 text-note font-medium text-u-accent hover:underline"
                    >
                      Preview
                      <Icon d={ICONS.externalLink} size={12} />
                    </a>
                  )
                }
              />
              <NoticeOption
                label="Your own notice"
                description="A link to the notice on your website."
                checked={usesOwnNotice}
                disabled={noticeLocked}
                onSelect={() => handleNoticeChoice(true)}
              >
                {usesOwnNotice && (
                  <div className="mt-2">
                    <Input
                      type="url"
                      aria-label="Privacy notice link"
                      value={draft.noticeUrl}
                      maxLength={2048}
                      readOnly={noticeLocked}
                      placeholder="https://yourfirm.com/privacy"
                      invalid={!!errors.noticeUrl}
                      onChange={(event) => set("noticeUrl", event.target.value)}
                    />
                    <span aria-live="polite">
                      {errors.noticeUrl ? (
                        <span className="mt-1.5 block font-mono text-meta text-u-offlimits">{errors.noticeUrl}</span>
                      ) : noticeLocked ? (
                        <span className="mt-1.5 block font-mono text-meta text-u-text3">
                          To change it, publish a new version.
                        </span>
                      ) : null}
                    </span>
                  </div>
                )}
              </NoticeOption>
            </div>
          </fieldset>
        ) : (
          <div className="md:col-span-2">
            <Field
              label="Privacy notice link"
              error={errors.noticeUrl}
              hint={noticeLocked ? "To change it, publish a new version." : undefined}
            >
              <Input
                type="url"
                value={draft.noticeUrl}
                maxLength={2048}
                readOnly={noticeLocked}
                placeholder="https://yourfirm.com/privacy"
                invalid={!!errors.noticeUrl}
                onChange={(event) => set("noticeUrl", event.target.value)}
              />
            </Field>
          </div>
        )}
      </div>
      {usesOwnNotice && (
        <div className="max-w-[680px]">
          <NoticeVersionsBlock defaultUrl={saved.noticeUrl ?? ""} />
        </div>
      )}
      <div className="mt-4 max-w-[680px] border-t border-u-border pt-4">
        <div className="flex items-start justify-between gap-4">
          <div className="min-w-0">
            <div className="text-note font-medium text-u-text">Track consent</div>
            <p className="mt-0.5 text-note text-u-text3">
              Record each person's answer: yes for all roles, yes for one role, no consent yet, or declined.
            </p>
          </div>
          <Toggle
            label="Track consent"
            checked={tracking}
            disabled={trackLocked}
            onChange={(next) => set("trackConsent", next)}
          />
        </div>
        <p
          className={cn(
            "mt-1.5 font-mono text-meta",
            !consentRequired && !saved.readyForNotices ? "text-u-signal" : "text-u-text3",
          )}
        >
          {trackHintOf(draft.jurisdiction, consentRequired, saved.readyForNotices, tracking)}
        </p>
      </div>
      {tracking && (
        <div className="mt-3.5 max-w-[680px]">
          <label className="mb-2.5 flex flex-wrap items-center gap-2 text-note font-medium text-u-text">
            Consent for all roles lasts
            <Select
              density="compact"
              className="w-auto"
              aria-label="Consent for all roles lasts"
              value={draft.keepOnFileMonths}
              onChange={(event) => set("keepOnFileMonths", Number(event.target.value) as KeepOnFileMonths)}
            >
              {KEEP_MONTHS.map((months) => (
                <option key={months} value={months}>
                  {months} months
                </option>
              ))}
            </Select>
          </label>
          <p className="flex gap-2.5 rounded-u-chip border border-u-border bg-u-surface px-3 py-2.5 text-note text-u-text2">
            <Icon d={ICONS.info} size={15} className="mt-0.5 flex-none text-u-text3" />
            <span>{timingLineOf(draft.keepOnFileMonths)}</span>
          </p>
          {saved.readyForNotices && (
            <RenewalEmailBlock firmName={saved.controllerName ?? ""} keepOnFileMonths={draft.keepOnFileMonths} />
          )}
          {saved.trackConsent && (
            <div className="mt-3 flex flex-wrap items-center gap-2.5 border-t border-u-border pt-3">
              <span className="min-w-0 flex-1">
                <span className="block text-note font-medium text-u-text">Consent register</span>
                <span className="mt-0.5 block font-mono text-meta text-u-text3">
                  Every answer, who recorded it, how and when, and what proves it, as a CSV.
                </span>
              </span>
              <Button
                type="button"
                variant="secondary"
                size="sm"
                aria-label="Download consent register"
                loading={register.isPending}
                onClick={() => register.mutate()}
              >
                <Icon d={ICONS.download} size={13} />
                Download
              </Button>
            </div>
          )}
        </div>
      )}
    </SettingsCard>
  );
}

function NoticeOption({
  label,
  description,
  checked,
  disabled,
  onSelect,
  aside,
  children,
}: {
  label: string;
  description: string;
  checked: boolean;
  disabled: boolean;
  onSelect: () => void;
  aside?: ReactNode;
  children?: ReactNode;
}) {
  const id = useId();
  return (
    <div
      className={cn(
        "flex items-start gap-2.5 rounded-u-chip border px-3 py-2.5",
        checked ? "border-u-accent bg-u-accent-tint" : "border-u-border bg-u-surface",
      )}
    >
      <input
        id={id}
        type="radio"
        name="candidate-privacy-notice"
        aria-describedby={`${id}-description`}
        checked={checked}
        disabled={disabled && !checked}
        onChange={onSelect}
        className="mt-1 accent-u-accent"
      />
      <div className="min-w-0 flex-1">
        <label htmlFor={id} className="block cursor-pointer text-note font-medium text-u-text">
          {label}
        </label>
        <span id={`${id}-description`} className="mt-0.5 block font-mono text-meta text-u-text3">
          {description}
        </span>
        {children}
      </div>
      {aside}
    </div>
  );
}
