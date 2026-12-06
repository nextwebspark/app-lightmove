import { useMutation, useQuery, useQueryClient } from "@tanstack/react-query";
import { useEffect, useState, type ReactNode } from "react";
import { Link, useNavigate, useParams } from "react-router-dom";
import { Icon, ICONS } from "../../../components/layout/Icon";
import { Button, Field, FormError, Input, Select, TextArea, useToast } from "../../../components/ui";
import { ConfirmDialog } from "../../../components/ui/ConfirmDialog";
import { CurrencySelect } from "../../../components/ui/CurrencySelect";
import { ApiRequestError } from "../../../lib/apiClient";
import { cn } from "../../../lib/cn";
import { codeOf, messageFor } from "../../../lib/errorCodes";
import { formatInstantDate } from "../../../lib/format";
import {
  noticePairLabel,
  noticePeriodOfPair,
  NOTICE_PERIODS,
  pairOfNoticePeriod,
} from "../../../lib/noticePeriod";
import { SENIORITY_LABELS, SENIORITY_TIERS } from "../../../lib/seniority";
import { PlatformTwoFactorRequired } from "../../platform/components/PlatformTwoFactorRequired";
import { POSITION_TEMPLATES_KEY } from "../../position/api/positionApi";
import { useWorkspaceCurrency } from "../../workspace/lib/useWorkspaceCurrency";
import type {
  BaseSalaryMode,
  BonusBasis,
  EmploymentType,
  IncentiveType,
  PositionDiscipline,
  PositionSeniority,
} from "../../position/api/types";
import { CompetencyPanel } from "../components/CompetencyPanel";
import { CriteriaCard } from "../components/CriteriaCard";
import { SegmentedControl } from "../components/fields";
import { moveRow, toggle } from "../../position/lib/competencyRows";
import {
  BASE_SALARY_MODE_LABELS,
  BONUS_BASIS_LABELS,
  EMPLOYMENT_TYPE_LABELS,
  INCENTIVE_TYPE_LABELS,
} from "../../position/lib/labels";
import * as templateApi from "../api/templateAdminApi";
import type { TemplateDetail, TemplateScope } from "../api/types";
import { BenefitLines } from "../components/BenefitLines";
import { ChipListField } from "../components/ChipListField";
import { TemplateBadge } from "../components/TemplateBadge";
import { DISCIPLINE_LABELS, DISCIPLINES, SCOPE_COPY } from "../lib/labels";
import { blankDraft, draftOf, draftProblems, requestOf, type TemplateDraft } from "../lib/templateDraft";
import { templatesWording } from "../wording";

type Lifecycle = "archive" | "restore" | "hide" | "show" | "reset" | "delete";

const LIFECYCLE: Record<Lifecycle, { label: string; destructive: boolean; confirm: string | null }> = {
  archive: { label: "Archive template", destructive: true, confirm: null },
  restore: { label: "Restore template", destructive: false, confirm: null },
  hide: { label: "Hide from my firm", destructive: false, confirm: null },
  show: { label: "Show to my firm", destructive: false, confirm: null },
  reset: {
    label: "Reset to library",
    destructive: true,
    confirm: "Your firm's copy is deleted and the Uncava library version takes its place. Mandates already drafted keep what they have.",
  },
  delete: {
    label: "Delete template",
    destructive: true,
    confirm: "The template is deleted for your firm. Mandates already drafted from it keep what they have.",
  },
};

const BANNER_TONES = {
  accent: "border-u-border bg-u-accent-tint",
  signal: "border-u-signal bg-u-signal-tint",
  plain: "border-u-border-strong bg-u-raised",
} as const;

/** The lifecycle moves an Undo can take back: each is one flag, and the reverse flips it. */
const REVERSE_OF: Partial<Record<Lifecycle, Lifecycle>> = { archive: "restore", hide: "show" };

/** One template, opened from either Templates list — or a new one, at `…/new`. */
export function TemplateEditorPage({ scope }: { scope: TemplateScope }) {
  const { code } = useParams();
  // Keyed, so arriving at a created template's own URL starts a fresh editor instead of carrying the
  // new-template state across.
  return <TemplateEditor key={code ?? "new"} scope={scope} code={code ?? null} />;
}

function TemplateEditor({ scope, code }: { scope: TemplateScope; code: string | null }) {
  const queryClient = useQueryClient();
  const navigate = useNavigate();
  const toast = useToast();
  const { heading, path } = SCOPE_COPY[scope];

  const detailQuery = useQuery({
    queryKey: templateApi.TEMPLATE_DETAIL_KEY(scope, code ?? ""),
    queryFn: ({ signal }) => templateApi.getTemplate(scope, code!, signal),
    enabled: code !== null,
  });
  const detail = detailQuery.data ?? null;

  const workspaceCurrency = useWorkspaceCurrency();
  const [draft, setDraft] = useState<TemplateDraft | null>(null);
  const [dirty, setDirty] = useState(false);
  const [lockedTechnical, setLockedTechnical] = useState<ReadonlySet<string>>(new Set());
  const [lockedBehavioural, setLockedBehavioural] = useState<ReadonlySet<string>>(new Set());
  const [failure, setFailure] = useState<unknown>(null);
  const [confirming, setConfirming] = useState<Lifecycle | null>(null);

  // Seeded once from the server copy: a background refetch must never overwrite an edit in progress.
  useEffect(() => {
    if (detail && draft === null) setDraft(draftOf(detail));
  }, [detail, draft]);

  // A new template waits for the workspace's currency: seeded on a cold cache, it kept the fallback for good.
  useEffect(() => {
    if (code === null && draft === null && workspaceCurrency.isSettled) {
      setDraft(blankDraft(workspaceCurrency.currency));
    }
  }, [code, draft, workspaceCurrency.isSettled, workspaceCurrency.currency]);

  useEffect(() => {
    if (!dirty) return;
    const warn = (event: BeforeUnloadEvent) => event.preventDefault();
    window.addEventListener("beforeunload", warn);
    return () => window.removeEventListener("beforeunload", warn);
  }, [dirty]);

  const update = (changes: Partial<TemplateDraft>) => {
    setDraft((current) => (current ? { ...current, ...changes } : current));
    setDirty(true);
  };

  const refreshLists = () => {
    void queryClient.invalidateQueries({ queryKey: templateApi.TEMPLATE_ADMIN_KEY(scope) });
    void queryClient.invalidateQueries({ queryKey: POSITION_TEMPLATES_KEY });
  };

  const adopt = (saved: TemplateDetail) => {
    queryClient.setQueryData(templateApi.TEMPLATE_DETAIL_KEY(scope, saved.code), saved);
    setDraft(draftOf(saved));
    setLockedTechnical(new Set());
    setLockedBehavioural(new Set());
    setDirty(false);
    refreshLists();
  };

  const save = useMutation({
    mutationFn: (current: TemplateDraft) =>
      code === null
        ? templateApi.createTemplate(scope, requestOf(current, null))
        : templateApi.saveTemplate(scope, code, requestOf(current, detail?.version ?? null)),
    onMutate: () => setFailure(null),
    onSuccess: (saved) => {
      adopt(saved);
      toast(savedMessage(scope, detail));
      if (code === null) navigate(`${path}/${encodeURIComponent(saved.code)}`, { replace: true });
    },
    onError: setFailure,
  });

  const lifecycle = useMutation({
    mutationFn: async (action: Lifecycle): Promise<TemplateDetail | null> => {
      if (code === null || !detail) return null;
      switch (action) {
        case "archive":
        case "restore":
          return templateApi.setTemplateActive(code, action === "restore");
        case "hide":
        case "show":
          return templateApi.setTemplateHidden(code, action === "hide");
        case "reset":
          await templateApi.removeTemplate(code, detail.version);
          return templateApi.getTemplate(scope, code);
        case "delete":
          await templateApi.removeTemplate(code, detail.version);
          return null;
      }
    },
    onSuccess: (result, action) => {
      setConfirming(null);
      refreshLists();
      if (action === "delete") {
        toast(templatesWording.text("templateEditorPage.templateDeletedToast"));
        navigate(path);
        return;
      }
      if (!result) return;
      queryClient.setQueryData(templateApi.TEMPLATE_DETAIL_KEY(scope, result.code), result);
      // A reset replaces the content itself; the other four change only whether it is offered.
      if (action === "reset") adopt(result);
      const reverse = REVERSE_OF[action];
      if (reverse) toast.success(lifecycleMessage(action), { undo: () => lifecycle.mutate(reverse) });
      else toast(lifecycleMessage(action));
    },
    onError: (error) => {
      setConfirming(null);
      toast.error(messageFor(error));
    },
  });

  const reloadAfterConflict = async () => {
    const fresh = await detailQuery.refetch();
    if (fresh.data) adopt(fresh.data);
    setFailure(null);
  };

  const handleLifecycle = (action: Lifecycle) => {
    if (LIFECYCLE[action].confirm) setConfirming(action);
    else lifecycle.mutate(action);
  };

  if (codeOf(detailQuery.error) === "PLATFORM_TWO_FACTOR_REQUIRED") return <PlatformTwoFactorRequired />;

  if (code !== null && detailQuery.isError) {
    return (
      <>
        <BackLink path={path} heading={heading} dirty={false} />
        <p role="alert" className="mt-4 rounded-lg bg-u-offlimits-tint px-3 py-2.5 font-mono text-xs text-u-offlimits">
          {messageFor(detailQuery.error)}
        </p>
      </>
    );
  }

  if (!draft || (code !== null && !detail)) {
    return <p className="font-mono text-xs text-u-text3">Loading template…</p>;
  }

  const noticePeriod = noticePeriodOfPair(draft.noticeValue, draft.noticeUnit);
  // A template written outside the app, or before step three offered five periods, keeps saying what
  // it says: the exchange schema is deliberately wider than this picker.
  const noticeAsRecorded =
    !noticePeriod && draft.noticeValue != null && draft.noticeUnit != null
      ? noticePairLabel(draft.noticeValue, draft.noticeUnit)
      : null;

  const problems = draftProblems(draft);
  const lifecycleAction = code === null || !detail ? null : lifecycleOf(scope, detail);
  const banner = bannerOf(scope, detail);
  const saveLabel = saveLabelOf(scope, detail);
  const canSave = dirty && problems.length === 0 && !save.isPending;
  const stale = codeOf(failure) === "TEMPLATE_STALE";
  const serverProblems =
    failure instanceof ApiRequestError ? Object.values(failure.fieldErrors) : [];

  const saveButton = (
    <Button loading={save.isPending} disabled={!canSave} onClick={() => save.mutate(draft)}>
      {saveLabel}
    </Button>
  );

  return (
    <>
      <BackLink path={path} heading={heading} dirty={dirty} />

      <div className="mb-3.5 mt-2.5 flex flex-wrap items-start gap-3">
        <div className="min-w-0">
          <div className="flex flex-wrap items-center gap-2">
            <h1 className="text-[19px] font-semibold leading-tight">{draft.title.trim() || "Untitled template"}</h1>
            {detail && <TemplateBadge scope={scope} template={detail} />}
          </div>
          <div className="mt-1 font-mono text-xs text-u-text3">{metaLineOf(scope, detail)}</div>
        </div>
        <div className="ms-auto flex flex-none items-center gap-2.5">
          {dirty && <span className="font-mono text-[11.5px] font-medium text-u-accent">Unsaved changes</span>}
          {saveButton}
        </div>
      </div>

      <div
        className={cn(
          "mb-[18px] flex flex-wrap items-start gap-2.5 rounded-[10px] border px-3.5 py-3 font-mono text-xs leading-relaxed text-u-text2",
          BANNER_TONES[banner.tone],
        )}
      >
        <span className="min-w-[220px] flex-1">{banner.text}</span>
        {detail?.origin === "CUSTOMISED" && scope === "workspace" && (
          <Button variant="secondary" className="flex-none py-1.5 text-xs" onClick={() => handleLifecycle("reset")}>
            Reset to library
          </Button>
        )}
      </div>

      {stale ? (
        <div role="alert" className="mb-4 flex flex-wrap items-center gap-3 rounded-lg bg-u-offlimits-tint px-3 py-2.5 font-mono text-[11.5px] text-u-offlimits">
          <span className="flex-1">{messageFor(failure)}</span>
          <Button variant="secondary" className="py-1.5 text-xs" onClick={() => void reloadAfterConflict()}>
            Reload
          </Button>
        </div>
      ) : (
        <FormError message={failure ? serverProblems.join(" ") || messageFor(failure) : null} />
      )}

      <SectionCard
        title="Identity & matching"
        aside={templatesWording.text("templateEditorPage.howThePickerListsThis")}
      >
        <Field label="Title">
          <Input value={draft.title} maxLength={160} onChange={(e) => update({ title: e.target.value })} className="!bg-u-surface" />
        </Field>
        <div className="grid grid-cols-1 gap-x-4 md:grid-cols-2">
          <Field label="Discipline">
            <Select
              value={draft.discipline}
              onChange={(e) => update({ discipline: e.target.value as PositionDiscipline })}
              className="!bg-u-surface"
            >
              {DISCIPLINES.map((discipline) => (
                <option key={discipline} value={discipline}>
                  {DISCIPLINE_LABELS[discipline]}
                </option>
              ))}
            </Select>
          </Field>
          <Field label="Seniority">
            <Select
              value={draft.seniority}
              onChange={(e) => update({ seniority: e.target.value as PositionSeniority })}
              className="!bg-u-surface"
            >
              {SENIORITY_TIERS.map((tier) => (
                <option key={tier} value={tier}>
                  {SENIORITY_LABELS[tier]}
                </option>
              ))}
            </Select>
          </Field>
        </div>
        <Field label="Summary — one line under the title in the picker">
          <Input value={draft.summary} maxLength={300} onChange={(e) => update({ summary: e.target.value })} className="!bg-u-surface" />
        </Field>
        <ChipListField
          label="Match keywords"
          values={draft.keywords}
          placeholder="Add a keyword, e.g. group cfo"
          hint={templatesWording.text("templateEditorPage.aNewMandateWhoseRole")}
          max={20}
          maxLength={80}
          lowercase
          onChange={(keywords) => update({ keywords })}
        />
      </SectionCard>

      <SectionCard title="Position details" aside={templatesWording.text("templateEditorPage.stepOfTheBriefRole")}>
        <div className="grid grid-cols-1 gap-x-4 md:grid-cols-2">
          <Field label="Department">
            <Input value={draft.department} maxLength={160} onChange={(e) => update({ department: e.target.value })} className="!bg-u-surface" />
          </Field>
          <Field label="Employment type">
            <Select
              value={draft.employmentType ?? ""}
              onChange={(e) => update({ employmentType: (e.target.value || null) as EmploymentType | null })}
              className="!bg-u-surface"
            >
              <option value="">Not set</option>
              {Object.entries(EMPLOYMENT_TYPE_LABELS).map(([value, label]) => (
                <option key={value} value={value}>
                  {label}
                </option>
              ))}
            </Select>
          </Field>
        </div>
        <ChipListField
          label="Key responsibilities"
          values={draft.responsibilities}
          placeholder="Add a responsibility…"
          max={20}
          maxLength={200}
          onChange={(responsibilities) => update({ responsibilities })}
        />
        <Field label="Ideal profile">
          <TextArea
            rows={5}
            value={draft.narrative}
            maxLength={4000}
            onChange={(e) => update({ narrative: e.target.value })}
            className="!bg-u-surface font-sans leading-relaxed"
          />
        </Field>
      </SectionCard>

      <SectionCard
        title="Mandate context"
        aside={templatesWording.text("templateEditorPage.theStrategicPriorityPaletteStep")}
      >
        <ChipListField
          label="Strategic priorities"
          values={draft.strategicPriorities}
          placeholder="Add a priority…"
          max={20}
          maxLength={120}
          onChange={(strategicPriorities) => update({ strategicPriorities })}
        />
      </SectionCard>

      <SectionCard title="Reporting structure" aside={templatesWording.text("templateEditorPage.seedsStepSOrgChart")}>
        <div className="grid grid-cols-1 gap-x-4 md:grid-cols-2">
          <Field label="Reports to">
            <Input value={draft.reportsTo} maxLength={160} onChange={(e) => update({ reportsTo: e.target.value })} className="!bg-u-surface" />
          </Field>
          <Field label="Notice period">
            <Select
              value={noticePeriod ?? noticeAsRecorded ?? ""}
              aria-label="Notice period"
              onChange={(e) =>
                update(
                  e.target.value === noticeAsRecorded
                    ? {}
                    : (pairOfNoticePeriod(e.target.value) ?? { noticeValue: null, noticeUnit: null }),
                )
              }
              className="!bg-u-surface"
            >
              <option value="">Not set</option>
              {NOTICE_PERIODS.map((period) => (
                <option key={period.label} value={period.label}>
                  {period.label}
                </option>
              ))}
              {noticeAsRecorded && (
                <option value={noticeAsRecorded}>{noticeAsRecorded} (as recorded)</option>
              )}
            </Select>
          </Field>
        </div>
        <ChipListField
          label="Direct reports"
          values={draft.directReports}
          placeholder="Add a seat, e.g. Head of Treasury"
          max={30}
          maxLength={160}
          onChange={(directReports) => update({ directReports })}
        />
      </SectionCard>

      <SectionCard
        title="Compensation shape"
        aside={templatesWording.text("templateEditorPage.thePackagesShapeNeverIts")}
      >
        <div className="grid grid-cols-1 gap-x-4 md:grid-cols-2">
          <Field label="Currency">
            <CurrencySelect
              value={draft.currency}
              onChange={(code) => update({ currency: code })}
              className="bg-u-surface"
            />
          </Field>
          <div className="mb-4">
            <span className="mb-1.5 block font-mono text-[10px] font-semibold uppercase tracking-[0.12em] text-u-text3">
              Base salary quoted
            </span>
            <SegmentedControl<BaseSalaryMode>
              label="Base salary quoted"
              value={draft.baseSalaryMode}
              options={Object.entries(BASE_SALARY_MODE_LABELS).map(([value, label]) => ({
                value: value as BaseSalaryMode,
                label,
              }))}
              onChange={(baseSalaryMode) => update({ baseSalaryMode })}
            />
          </div>
          <Field label="Target bonus">
            <span className="flex gap-2">
              <Input
                type="number"
                min={0}
                step={0.01}
                value={draft.bonusValue ?? ""}
                onChange={(e) => update({ bonusValue: numberOrNull(e.target.value) })}
                className="w-24 flex-none !bg-u-surface"
              />
              <Select
                value={draft.bonusBasis ?? ""}
                aria-label="Bonus basis"
                onChange={(e) => update({ bonusBasis: (e.target.value || null) as BonusBasis | null })}
                className="!bg-u-surface"
              >
                <option value="">Not set</option>
                {Object.entries(BONUS_BASIS_LABELS).map(([value, label]) => (
                  <option key={value} value={value}>
                    {label}
                  </option>
                ))}
              </Select>
            </span>
          </Field>
          <Field label="Long-term incentive">
            <Select
              value={draft.incentiveType ?? ""}
              onChange={(e) => update({ incentiveType: (e.target.value || null) as IncentiveType | null })}
              className="!bg-u-surface"
            >
              <option value="">None</option>
              {Object.entries(INCENTIVE_TYPE_LABELS).map(([value, label]) => (
                <option key={value} value={value}>
                  {label}
                </option>
              ))}
            </Select>
          </Field>
        </div>
        <Field label="Incentive vesting">
          <Input
            value={draft.incentiveVesting}
            maxLength={200}
            onChange={(e) => update({ incentiveVesting: e.target.value })}
            className="!bg-u-surface"
          />
        </Field>
        <BenefitLines benefits={draft.benefits} onChange={(benefits) => update({ benefits })} />
      </SectionCard>

      <SectionCard title="Assessment" aside={templatesWording.text("templateEditorPage.whatACandidateIsScored")}>
        <div className="mb-4 flex flex-col gap-3.5">
          <CompetencyPanel
            title="Technical competencies"
            accent="accent"
            rows={draft.technical}
            locked={lockedTechnical}
            onChange={(technical) => update({ technical })}
            onToggleLock={(id) => setLockedTechnical(toggle(lockedTechnical, id))}
            onReorder={(fromId, toId) => update({ technical: moveRow(draft.technical, fromId, toId) })}
          />
          <CompetencyPanel
            title="Behavioural competencies"
            accent="signal"
            rows={draft.behavioural}
            locked={lockedBehavioural}
            onChange={(behavioural) => update({ behavioural })}
            onToggleLock={(id) => setLockedBehavioural(toggle(lockedBehavioural, id))}
            onReorder={(fromId, toId) => update({ behavioural: moveRow(draft.behavioural, fromId, toId) })}
          />
        </div>
        <CriteriaCard criteria={draft.criteria} onChange={(criteria) => update({ criteria })} />
      </SectionCard>

      {dirty && problems.length > 0 && (
        <ul className="mb-3 flex flex-col gap-0.5 font-mono text-[11.5px] text-u-offlimits">
          {problems.map((problem) => (
            <li key={problem}>{problem}</li>
          ))}
        </ul>
      )}

      <div className="flex flex-wrap items-center gap-2.5 pt-1">
        {lifecycleAction && (
          <Button
            variant="secondary"
            className={cn(LIFECYCLE[lifecycleAction].destructive && "!border-u-offlimits !text-u-offlimits hover:!bg-u-offlimits-tint")}
            loading={lifecycle.isPending}
            onClick={() => handleLifecycle(lifecycleAction)}
          >
            {LIFECYCLE[lifecycleAction].label}
          </Button>
        )}
        <div className="ms-auto">{saveButton}</div>
      </div>

      {confirming && (
        <ConfirmDialog
          open
          title={`${LIFECYCLE[confirming].label}?`}
          confirmLabel={LIFECYCLE[confirming].label}
          pending={lifecycle.isPending}
          onConfirm={() => lifecycle.mutate(confirming)}
          onClose={() => setConfirming(null)}
        >
          <p>{LIFECYCLE[confirming].confirm}</p>
        </ConfirmDialog>
      )}
    </>
  );
}

/** Asks before leaving with unsaved edits. The router here has no blocker, so the link guards itself. */
function BackLink({ path, heading, dirty }: { path: string; heading: string; dirty: boolean }) {
  const navigate = useNavigate();
  const [isConfirmingDiscard, setIsConfirmingDiscard] = useState(false);
  return (
    <>
      <Link
        to={path}
        onClick={(event) => {
          if (!dirty) return;
          event.preventDefault();
          setIsConfirmingDiscard(true);
        }}
        className="inline-flex items-center gap-1.5 text-xs font-medium text-u-text3 transition hover:text-u-text"
      >
        <Icon d={ICONS.back} size={14} />
        {heading}
      </Link>
      <ConfirmDialog
        open={isConfirmingDiscard}
        title="Discard your unsaved changes?"
        confirmLabel="Discard changes"
        onConfirm={() => navigate(path)}
        onClose={() => setIsConfirmingDiscard(false)}
      >
        <p>{templatesWording.text("templateEditorPage.whatYouChangedSinceThe")}</p>
      </ConfirmDialog>
    </>
  );
}

function SectionCard({ title, aside, children }: { title: string; aside: string; children: ReactNode }) {
  return (
    <section aria-label={title} className="mb-4 rounded-[10px] border border-u-border bg-u-raised p-5">
      <div className="text-[13px] font-semibold">{title}</div>
      <p className="mb-4 mt-0.5 font-mono text-[11.5px] text-u-text3">{aside}</p>
      {children}
    </section>
  );
}

function numberOrNull(text: string): number | null {
  if (text.trim() === "") return null;
  const value = Number(text);
  return Number.isFinite(value) ? value : null;
}

function lifecycleOf(scope: TemplateScope, detail: TemplateDetail): Lifecycle | null {
  if (scope === "library") {
    if (detail.fallback) return null;
    return detail.active ? "archive" : "restore";
  }
  switch (detail.origin) {
    case "CUSTOMISED":
      return "reset";
    case "OWN":
      return "delete";
    case "HIDDEN":
      return "show";
    default:
      return detail.fallback ? null : "hide";
  }
}

/** A firm looking at LightMove's own version of a template, which its first save turns into a copy. */
function isLibraryVersion(scope: TemplateScope, detail: TemplateDetail): boolean {
  return scope === "workspace" && (detail.origin === "LIBRARY" || detail.origin === "HIDDEN");
}

function saveLabelOf(scope: TemplateScope, detail: TemplateDetail | null): string {
  if (!detail) return "Create template";
  return isLibraryVersion(scope, detail) ? "Save as my firm's copy" : "Save";
}

function savedMessage(scope: TemplateScope, detail: TemplateDetail | null): string {
  if (!detail) return "Template created";
  if (scope === "library") return templatesWording.text("templateEditorPage.savedLiveForEveryWorkspace");
  return isLibraryVersion(scope, detail)
    ? templatesWording.text("templateEditorPage.savedAsYourFirmsCopy")
    : templatesWording.text("templateEditorPage.saved");
}

function lifecycleMessage(action: Lifecycle): string {
  switch (action) {
    case "archive":
      return templatesWording.text("templateEditorPage.archivedNoWorkspaceCanPick");
    case "restore":
      return templatesWording.text("templateEditorPage.restoredToTheLibrary");
    case "hide":
      return templatesWording.text("templateEditorPage.hiddenFromYourFirmsPicker");
    case "show":
      return templatesWording.text("templateEditorPage.backInYourFirmsPicker");
    case "reset":
      return templatesWording.text("templateEditorPage.resetToTheLibraryVersion");
    case "delete":
      return "Template deleted";
  }
}

function metaLineOf(scope: TemplateScope, detail: TemplateDetail | null): string {
  if (!detail) return "Not saved yet";
  const date = formatInstantDate(detail.revisedAt) ?? "—";
  if (isLibraryVersion(scope, detail)) {
    return templatesWording.text("templateEditorPage.uncavaLibraryUpdated", { code: detail.code, date });
  }
  return `${detail.code} · last saved${detail.revisedByName ? ` by ${detail.revisedByName}` : ""}, ${date}`;
}

function bannerOf(
  scope: TemplateScope,
  detail: TemplateDetail | null,
): { tone: keyof typeof BANNER_TONES; text: string } {
  if (!detail) {
    return scope === "library"
      ? { tone: "accent", text: "A new library template. Once saved, every workspace sees it in the picker." }
      : { tone: "plain", text: "A new template for your firm only." };
  }
  if (scope === "library") {
    if (detail.fallback) {
      return {
        tone: "accent",
        text: "Uncava library — and the fallback: a role title no keyword matches is drafted from this template, so it can't be archived.",
      };
    }
    if (!detail.active) {
      return {
        tone: "plain",
        text: "Archived. No workspace sees it in the picker or matches a title against it until it is restored. Workspace copies are unaffected.",
      };
    }
    const copies = detail.customisedByWorkspaces ?? 0;
    const keeping =
      copies === 0 ? "" : ` — ${copies} workspace${copies === 1 ? " has its" : "s have their"} own copy and keep${copies === 1 ? "s" : ""} it`;
    return {
      tone: "accent",
      text: `Uncava library. Saving updates every workspace that hasn't customised this template${keeping}. Mandates already drafted never change.`,
    };
  }
  switch (detail.origin) {
    case "CUSTOMISED":
      return detail.libraryChangedSinceCustomised
        ? {
            tone: "signal",
            text: "Your firm's copy. Uncava has updated the library version since you customised it. Reset to take the new version, or keep yours.",
          }
        : { tone: "plain", text: "Your firm's copy of a library template. Library updates don't reach it until you reset." };
    case "OWN":
      return { tone: "plain", text: "Your firm's own template — it isn't in the Uncava library." };
    case "HIDDEN":
      return {
        tone: "plain",
        text: "Hidden from your firm's picker and title matching. Saving an edit makes it your firm's own copy.",
      };
    default:
      return {
        tone: "accent",
        text: "You're viewing the Uncava library version. Saving creates your firm's own copy; library updates stop reaching it until you reset.",
      };
  }
}
