import { useMutation, useQueryClient } from "@tanstack/react-query";
import { useState } from "react";
import { Icon, ICONS } from "../../../components/layout/Icon";
import { Button, Field, Input, SegmentedControl, Select, Toggle, useToast } from "../../../components/ui";
import { ApiRequestError } from "../../../lib/apiClient";
import { cn } from "../../../lib/cn";
import { messageFor } from "../../../lib/errorCodes";
import * as candidatePrivacyApi from "../../candidates/api/candidatePrivacyApi";
import * as shareConsentApi from "../../candidates/api/shareConsentApi";
import type {
  CandidatePrivacyMode,
  CandidatePrivacySettings,
  CandidatePrivacySettingsChange,
  KeepOnFileMonths,
  PrivacyJurisdiction,
} from "../../candidates/api/candidatePrivacyApi";
import type { LawfulBasis } from "../../candidates/api/types";
import { LAWFUL_BASES } from "../../candidates/lib/candidatePrivacy";
import { useWorkspaceVocabulary } from "../../workspace/lib/vocabulary";
import { NoticeVersionsBlock } from "./NoticeVersionsBlock";
import { RenewalEmailBlock } from "./RenewalEmailBlock";
import { CONTACT_LOOKUP_CONFIG_KEY } from "../../contactlookup/api/contactLookupApi";
import { settingsWording } from "../wording";

type Errors = Partial<Record<"privacyContactEmail" | "noticeUrl" | "renewalDaysBefore", string>>;

const MODES = [
  { value: "notices", label: "Notices" },
  { value: "consent", label: "Notices and consent requests" },
] as const;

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

const EMAIL = /^[^@\s]+@[^@\s]+\.[^@\s]+$/;
const HTTPS_LINK = /^https:\/\/\S+\.\S+/i;

/** What the card holds; a jurisdiction held in consent mode is drawn in it even should the row say otherwise. */
function draftOf(saved: CandidatePrivacySettings): CandidatePrivacySettingsChange {
  return {
    controllerName: saved.controllerName ?? "",
    privacyContactEmail: saved.privacyContactEmail ?? "",
    noticeUrl: saved.noticeUrl ?? "",
    defaultLawfulBasis: saved.defaultLawfulBasis,
    privacyMode: saved.consentRequired ? "consent" : saved.privacyMode,
    keepOnFile: saved.keepOnFile,
    keepOnFileMonths: saved.keepOnFileMonths,
    shareWithClient: saved.shareWithClient,
    marketing: saved.marketing,
    renewalDaysBefore: saved.renewalDaysBefore,
    jurisdiction: saved.jurisdiction,
  };
}

function modeHintOf(locked: boolean, required: boolean, mode: CandidatePrivacyMode): string {
  if (required) return settingsWording.text("candidatePrivacyCard.yourJurisdictionAsksForConsent");
  if (locked) return settingsWording.text("candidatePrivacyCard.saveYourFirmsNamePrivacy");
  return mode === "consent"
    ? settingsWording.text("candidatePrivacyCard.candidatesAreToldAndAsked")
    : settingsWording.text("candidatePrivacyCard.candidatesAreToldNotAsked");
}

function renewalHintOf(days: number): string {
  if (!Number.isInteger(days)) return settingsWording.text("candidatePrivacyCard.enterToDaysNeverAsks");
  return days === 0
    ? settingsWording.text("candidatePrivacyCard.neverAskedAgainConsentSimply")
    : settingsWording.text("candidatePrivacyCard.theCandidateGetsOneEmail", { days });
}

function errorsOf(draft: CandidatePrivacySettingsChange): Errors {
  const errors: Errors = {};
  if (draft.privacyContactEmail.trim() && !EMAIL.test(draft.privacyContactEmail.trim())) {
    errors.privacyContactEmail = settingsWording.text("candidatePrivacyCard.enterAnEmailAddress");
  }
  if (draft.noticeUrl.trim() && !HTTPS_LINK.test(draft.noticeUrl.trim())) {
    errors.noticeUrl = settingsWording.text("candidatePrivacyCard.enterALinkStartingWith");
  }
  if (!Number.isInteger(draft.renewalDaysBefore) || draft.renewalDaysBefore < 0 || draft.renewalDaysBefore > 90) {
    errors.renewalDaysBefore = settingsWording.text("candidatePrivacyCard.enterToDays");
  }
  return errors;
}

/**
 * Settings → Data & retention → Candidate privacy (#923, `Settings.dc.html`, `data`): the firm as controller of the
 * people it holds. Every privacy notice and outreach email names it; no notice can go until the first three are set.
 * Consent mode (#1267, `privacyMode`) adds the purposes a candidate can be asked about.
 */
export function CandidatePrivacyCard({ saved }: { saved: CandidatePrivacySettings }) {
  const queryClient = useQueryClient();
  const toast = useToast();
  const { unitLower } = useWorkspaceVocabulary();
  const [draft, setDraft] = useState(() => draftOf(saved));
  const [errors, setErrors] = useState<Errors>({});

  const register = useMutation({
    mutationFn: () => shareConsentApi.saveConsentRegister(),
    onSuccess: () => toast.success(settingsWording.text("candidatePrivacyCard.downloadingTheConsentRegisterAsToast")),
    onError: (error) => toast.error(messageFor(error)),
  });
  const save = useMutation({
    // The mode drawn, not the draft's: a locked control must never send what it does not show.
    mutationFn: () => candidatePrivacyApi.putCandidatePrivacy({ ...draft, privacyMode: mode }),
    onSuccess: (next) => {
      queryClient.setQueryData(candidatePrivacyApi.CANDIDATE_PRIVACY_KEY, next);
      // The jurisdiction also decides whether contact lookup is held off (#1480).
      void queryClient.invalidateQueries({ queryKey: CONTACT_LOOKUP_CONFIG_KEY });
      setDraft(draftOf(next));
      toast(settingsWording.text("candidatePrivacyCard.candidatePrivacySavedToast"));
    },
    onError: (error) => {
      if (error instanceof ApiRequestError && Object.keys(error.fieldErrors).length > 0) {
        setErrors({
          privacyContactEmail: error.fieldErrors.privacyContactEmail,
          noticeUrl: error.fieldErrors.noticeUrl,
          renewalDaysBefore: error.fieldErrors.renewalDaysBefore,
        });
        return;
      }
      toast.error(messageFor(error));
    },
  });

  const unchanged = JSON.stringify(draft) === JSON.stringify(draftOf(saved));
  const set = <K extends keyof CandidatePrivacySettingsChange>(key: K, value: CandidatePrivacySettingsChange[K]) => {
    setDraft((current) => ({ ...current, [key]: value }));
    setErrors((current) => ({ ...current, [key]: undefined }));
  };
  // B13: a jurisdiction that requires consent holds the mode, whether or not the details are saved yet. The default
  // basis stays the firm's own: consent mode asks people, it never tells them their details rest on a consent.
  const consentRequired = draft.jurisdiction !== null && saved.consentRequiredJurisdictions.includes(draft.jurisdiction);
  const modeLocked = !saved.readyForNotices || consentRequired;
  const mode = consentRequired ? "consent" : modeLocked ? "notices" : draft.privacyMode;
  const handleJurisdiction = (next: PrivacyJurisdiction) => {
    const requires = saved.consentRequiredJurisdictions.includes(next);
    setDraft((current) => ({
      ...current,
      jurisdiction: next,
      // Leaving a held jurisdiction with no details saved falls back to notices, the only mode it can save.
      privacyMode: requires ? "consent" : saved.readyForNotices ? current.privacyMode : "notices",
    }));
  };
  const purposes = [
    {
      key: "keepOnFile",
      label: "Keep my details on file for future roles",
      description: settingsWording.text("candidatePrivacyCard.whileItsGivenTheCandidate"),
    },
    {
      key: "shareWithClient",
      label: "Share my profile with a client for a specific role",
      description: settingsWording.text("candidatePrivacyCard.askedForOnePositionAt", { unitLower }),
    },
    {
      key: "marketing",
      label: "Career and market updates",
      description: settingsWording.text("candidatePrivacyCard.recordedOnlyUncavaSendsNo"),
    },
  ] as const;

  const handleSave = () => {
    const found = errorsOf(draft);
    if (Object.keys(found).length > 0) {
      setErrors(found);
      return;
    }
    save.mutate();
  };

  return (
    <section aria-label="Candidate privacy" className="rounded-u-card border border-u-border bg-u-raised p-5">
      <div className="text-body font-semibold text-u-text">Candidate privacy</div>
      <p className="mt-0.5 font-mono text-meta text-u-text3">
        {settingsWording.text("candidatePrivacyCard.whatThePeopleYouHold")}
      </p>
      <div className="mt-3.5 max-w-[560px]">
        <Field
          label="Jurisdiction"
          hint={
            consentRequired
              ? settingsWording.text("candidatePrivacyCard.consentRequestsStayOnIn")
              : settingsWording.text("candidatePrivacyCard.whereYourFirmIsRegulated")
          }
        >
          <Select
            density="compact"
            className="w-auto"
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
        <Field label="Firm's legal name" hint={settingsWording.text("candidatePrivacyCard.namedAsTheControllerIn")}>
          <Input
            value={draft.controllerName}
            maxLength={200}
            placeholder="Meridian Search Partners FZ-LLC"
            onChange={(event) => set("controllerName", event.target.value)}
          />
        </Field>
        <Field
          label="Privacy contact email"
          error={errors.privacyContactEmail}
          hint={settingsWording.text("candidatePrivacyCard.repliesToAPrivacyNotice")}
        >
          <Input
            type="email"
            value={draft.privacyContactEmail}
            maxLength={320}
            placeholder="privacy@yourfirm.com"
            invalid={!!errors.privacyContactEmail}
            onChange={(event) => set("privacyContactEmail", event.target.value)}
          />
        </Field>
        <Field
          label="Privacy notice link"
          error={errors.noticeUrl}
          hint={
            saved.noticeVersion
              ? settingsWording.text("candidatePrivacyCard.theLinkOfVersionTo", { noticeVersion: saved.noticeVersion })
              : settingsWording.text("candidatePrivacyCard.yourFirmsOwnPrivacyNotice")
          }
        >
          <Input
            type="url"
            value={draft.noticeUrl}
            maxLength={2048}
            readOnly={!!saved.noticeVersion}
            placeholder="https://yourfirm.com/privacy"
            invalid={!!errors.noticeUrl}
            onChange={(event) => set("noticeUrl", event.target.value)}
          />
        </Field>
        <NoticeVersionsBlock defaultUrl={saved.noticeUrl ?? ""} />
        <Field
          label="Default lawful basis"
          hint={settingsWording.text("candidatePrivacyCard.recordedForEveryCandidateUnless")}
        >
          <Select
            density="compact"
            className="w-auto"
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
        <div className="mb-3.5">
          <div className="mb-1.5 text-note font-medium text-u-text2">Mode</div>
          <fieldset disabled={modeLocked} className={cn("m-0 border-0 p-0", modeLocked && "opacity-60")}>
            <SegmentedControl
              label="Mode"
              variant="uncava"
              options={MODES}
              value={mode}
              onChange={(next) => set("privacyMode", next)}
            />
          </fieldset>
          <p
            className={cn("mt-1.5 font-mono text-meta", modeLocked && !consentRequired ? "text-u-signal" : "text-u-text3")}
          >
            {modeHintOf(modeLocked, consentRequired, mode)}
          </p>
        </div>
      </div>
      {mode === "consent" && (
        <div aria-label="Consent requests" role="group" className="mt-1 max-w-[620px] border-t border-u-border pt-4">
          <div className="text-note font-semibold text-u-text">Consent requests</div>
          <p className="mt-0.5 font-mono text-meta text-u-text3">
            {settingsWording.text("candidatePrivacyCard.eachIsAskedOnIts")}
          </p>
          <div className="mt-3 divide-y divide-u-border">
            {purposes.map((purpose) => (
              <div key={purpose.key} className="flex items-start justify-between gap-4 py-3">
                <div className="min-w-0">
                  <div className="text-note font-medium text-u-text">{purpose.label}</div>
                  <p className="mt-0.5 text-note text-u-text3">{purpose.description}</p>
                  {purpose.key === "keepOnFile" && (
                    <label className="mt-2 flex items-center gap-2 text-note text-u-text2">
                      <span>Valid for</span>
                      <Select
                        density="compact"
                        className="w-auto"
                        aria-label="Valid for"
                        disabled={!draft.keepOnFile}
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
                  )}
                </div>
                <Toggle
                  label={purpose.label}
                  checked={draft[purpose.key]}
                  onChange={(checked) => set(purpose.key, checked)}
                />
              </div>
            ))}
          </div>
          <div className="mt-1 border-t border-u-border pt-3">
            <label className="flex flex-wrap items-center gap-2 text-note font-medium text-u-text">
              Ask again
              <Input
                type="number"
                min={0}
                max={90}
                aria-label="Days before consent ends"
                className="w-16"
                invalid={!!errors.renewalDaysBefore}
                value={Number.isNaN(draft.renewalDaysBefore) ? "" : String(draft.renewalDaysBefore)}
                onChange={(event) =>
                  // An empty field is no number at all, never 0: Number("") would quietly mean "never ask again".
                  set("renewalDaysBefore", event.target.value.trim() === "" ? Number.NaN : Number(event.target.value))
                }
              />
              days before consent ends
            </label>
            <p
              role={errors.renewalDaysBefore ? "alert" : undefined}
              className={cn("mt-1.5 font-mono text-meta", errors.renewalDaysBefore ? "text-u-offlimits" : "text-u-text3")}
            >
              {errors.renewalDaysBefore ?? renewalHintOf(draft.renewalDaysBefore)}
            </p>
          </div>
          {saved.readyForNotices && (
            <RenewalEmailBlock firmName={saved.controllerName ?? ""} keepOnFileMonths={draft.keepOnFileMonths} />
          )}
          {saved.privacyMode === "consent" && (
            <div className="mt-3.5 flex flex-wrap items-center gap-3">
              <Button
                type="button"
                variant="secondary"
                size="sm"
                loading={register.isPending}
                onClick={() => register.mutate()}
              >
                <Icon d={ICONS.download} size={13} />
                Download consent register
              </Button>
              <span className="font-mono text-meta text-u-text3">
                {settingsWording.text("candidatePrivacyCard.everyRequestAndAnswerAs")}
              </span>
            </div>
          )}
        </div>
      )}
      <div className="mt-3.5 flex gap-2.5 rounded-u-chip border border-u-border bg-u-surface px-3 py-2.5 font-mono text-meta text-u-text2">
        <Icon d={ICONS.info} size={15} className="mt-px flex-none text-u-text3" />
        <span>
          {!saved.readyForNotices
            ? settingsWording.text("candidatePrivacyCard.fillInYourFirmsName")
            : mode === "consent"
              ? settingsWording.text("candidatePrivacyCard.privacyNoticesAndConsentRequests", {
                controllerName: saved.controllerName,
              })
              : settingsWording.text("candidatePrivacyCard.privacyNoticesGoFromUncava", {
                controllerName: saved.controllerName,
              })}
        </span>
      </div>
      <div className="mt-4 flex justify-end">
        <Button type="button" size="md" loading={save.isPending} disabled={unchanged} onClick={handleSave}>
          Save changes
        </Button>
      </div>
    </section>
  );
}
