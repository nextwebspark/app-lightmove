import { useMutation, useQuery, useQueryClient } from "@tanstack/react-query";
import { useRef, useState, type ChangeEvent, type ReactNode } from "react";
import { useNavigate, useParams } from "react-router-dom";
import { Icon, ICONS } from "../../../components/layout/Icon";
import { Button, CardsSkeleton, Field, Input, Select, Spinner, useToast } from "../../../components/ui";
import { cn } from "../../../lib/cn";
import { formatInstantDate } from "../../../lib/datetime";
import { codeOf, messageFor } from "../../../lib/errorCodes";
import { saveBlob } from "../../../lib/saveBlob";
import * as reportSettingsApi from "../api/reportSettingsApi";
import * as reportTemplatesApi from "../api/reportTemplatesApi";
import type { ReportTemplate, ReportTemplateChange, TemplateLeftoverDecision, TemplatePart } from "../api/types";
import { AttachmentCategoryTicks } from "../components/AttachmentCategoryTicks";
import { ReportTemplatesBackLink } from "../components/ReportTemplatesBackLink";
import { TemplateChoiceBlock } from "../components/TemplateChoiceBlock";
import { TemplateLeftoversBlock } from "../components/TemplateLeftoversBlock";
import { TemplateRefusalNotice, TemplateSummaryLines } from "../components/TemplateNotices";
import { indentOf, PART_COLUMNS, TemplatePartRow } from "../components/TemplatePartRow";
import { TemplatePill, TemplateStatusPill } from "../components/TemplatePills";
import { TemplateRatingBlock } from "../components/TemplateRatingBlock";
import { TemplateRepeatBlock } from "../components/TemplateRepeatBlock";
import {
  changeOf,
  isBeingRead,
  partOf,
  type PartEdit,
  publishBlockedBy,
  READING_POLL_MS,
  readFailureOf,
  rebased,
  REPORT_LANGUAGES,
  REPORT_TEMPLATES_PATH,
  templateFileRefusal,
  WORD_FILES,
} from "../lib/reportTemplates";
import { failureToShow, pollingWhile } from "../lib/polling";
import { confidentialReportsWording } from "../wording";

const LONGEST_HINT = 500;

type TemplateKey = ReturnType<typeof reportTemplatesApi.reportTemplateKey>;

/**
 * Settings → Confidential report templates → an uploaded template's field review (`SettingsReportTemplatesReview
 * .dc.html`): what reading it found, grouped by the template's own sections, each change kept as it is made.
 */
export function ReportTemplateReviewPage() {
  const { templateId = "" } = useParams();
  const templateKey = reportTemplatesApi.reportTemplateKey(templateId);
  const template = useQuery({
    queryKey: templateKey,
    queryFn: ({ signal }) => reportTemplatesApi.getReportTemplate(templateId, signal),
    refetchInterval: pollingWhile<ReportTemplate>((read) => isBeingRead(read?.readStatus), READING_POLL_MS),
  });

  if (failureToShow(template)) {
    return (
      <>
        <ReportTemplatesBackLink />
        <p className="text-note text-u-text3">{messageFor(template.error)}</p>
      </>
    );
  }
  if (template.data === undefined) {
    return <CardsSkeleton />;
  }
  return <TemplateReview template={template.data} templateKey={templateKey} />;
}

function TemplateReview({ template, templateKey }: { template: ReportTemplate; templateKey: TemplateKey }) {
  const queryClient = useQueryClient();
  const toast = useToast();
  const navigate = useNavigate();
  const replaceInput = useRef<HTMLInputElement>(null);
  const [hint, setHint] = useState("");
  const settings = useQuery({
    queryKey: reportSettingsApi.REPORT_SETTINGS_KEY,
    queryFn: ({ signal }) => reportSettingsApi.getReportSettings(signal),
  });

  /**
   * The template as the last answer left it. Changes queue behind each other in one scope, so each is built from this
   * when it is sent: one built from what the screen drew when it was made would undo a change still on its way.
   */
  const latest = () => queryClient.getQueryData<ReportTemplate>(templateKey) ?? template;
  const versionNow = () => latest().version;
  const scope = { id: `report-template-${template.id}` };
  const keep = (next: ReportTemplate) => {
    queryClient.setQueryData(templateKey, next);
    void queryClient.invalidateQueries({ queryKey: reportTemplatesApi.REPORT_TEMPLATES_KEY, exact: true });
  };
  const refuse = (error: unknown) => {
    const code = codeOf(error);
    if (code === "NOT_FOUND") {
      toast.error(confidentialReportsWording.text("reportTemplateReviewPage.thisTemplateWasDeletedToast"));
      void queryClient.invalidateQueries({ queryKey: reportTemplatesApi.REPORT_TEMPLATES_KEY, exact: true });
      navigate(REPORT_TEMPLATES_PATH);
      return;
    }
    toast.error(messageFor(error));
    if (code === "REPORT_TEMPLATE_STALE" || code === "REPORT_TEMPLATE_BEING_READ") {
      void queryClient.invalidateQueries({ queryKey: templateKey });
    }
  };
  const changing = { scope, onSuccess: keep, onError: refuse };

  const change = useMutation({
    ...changing,
    mutationFn: (patchOf: (now: ReportTemplate) => ReportTemplateChange) =>
      reportTemplatesApi.changeReportTemplate(template.id, patchOf(latest())),
  });
  const changePart = useMutation({
    ...changing,
    mutationFn: ({ part, edit }: { part: TemplatePart; edit: PartEdit }) => {
      const now = latest();
      return reportTemplatesApi.changeTemplatePart(template.id, part.id, changeOf(now, partOf(now, part.id) ?? part, edit));
    },
  });
  const confirmPart = useMutation({
    ...changing,
    mutationFn: (part: TemplatePart) => reportTemplatesApi.confirmTemplatePart(template.id, part.id, versionNow()),
  });
  const keepChoice = useMutation({
    ...changing,
    mutationFn: ({ choiceId, option }: { choiceId: string; option: number }) =>
      reportTemplatesApi.changeTemplateChoice(template.id, choiceId, versionNow(), option),
  });
  const saveRating = useMutation({
    ...changing,
    mutationFn: ({ levels, bands, examples }: { levels: string[]; bands: number[]; examples: boolean }) =>
      reportTemplatesApi.changeTemplateRating(template.id, versionNow(), levels, bands, examples),
  });
  const changeRepeat = useMutation({
    ...changing,
    mutationFn: ({ repeatId, keepExamples }: { repeatId: string; keepExamples: boolean }) =>
      reportTemplatesApi.changeTemplateRepeat(template.id, repeatId, versionNow(), keepExamples),
  });
  const decideLeftovers = useMutation({
    ...changing,
    mutationFn: ({ paragraphs, decision }: { paragraphs: string[]; decision: TemplateLeftoverDecision }) =>
      reportTemplatesApi.decideTemplateLeftovers(template.id, versionNow(), paragraphs, decision),
  });
  const publish = useMutation({
    ...changing,
    mutationFn: () => reportTemplatesApi.publishReportTemplate(template.id, versionNow()),
    onSuccess: (published: ReportTemplate) => {
      keep(published);
      toast(confidentialReportsWording.text("reportTemplateReviewPage.isReadyResearchersCanPickToast", {
        name: published.name,
      }));
    },
  });
  const makeDefault = useMutation({
    mutationFn: () => reportTemplatesApi.makeDefaultTemplate(template.id),
    onSuccess: () => {
      void queryClient.invalidateQueries({ queryKey: reportTemplatesApi.REPORT_TEMPLATES_KEY });
      toast(confidentialReportsWording.text("reportTemplateReviewPage.isNowTheDefaultForToast", {
        name: template.name,
      }));
    },
    onError: refuse,
  });
  const readAgain = useMutation({
    ...changing,
    mutationFn: (withHint: string) => reportTemplatesApi.readTemplateAgain(template.id, versionNow(), withHint),
    onSuccess: (next: ReportTemplate, withHint: string) => {
      keep(next);
      setHint("");
      toast(
        withHint.trim()
          ? confidentialReportsWording.text("reportTemplateReviewPage.readingTheTemplateAgainWithToast")
          : confidentialReportsWording.text("reportTemplateReviewPage.readingTheTemplateAgainPartsToast"),
      );
    },
  });
  const replace = useMutation({
    ...changing,
    mutationFn: (file: File) => reportTemplatesApi.replaceTemplateFile(template.id, file),
    onSuccess: (next: ReportTemplate) => {
      keep(next);
      toast(confidentialReportsWording.text("reportTemplateReviewPage.theNewFileIsBeingToast"));
    },
  });
  const previewFormat = settings.data?.pdfPreview === false ? "docx" : "pdf";
  const preview = useMutation({
    mutationFn: () => reportTemplatesApi.previewReportTemplate(template.id, previewFormat),
    onSuccess: (blob) => saveBlob(blob, `${template.name} preview.${previewFormat}`),
    onError: refuse,
  });
  const tagged = useMutation({
    mutationFn: () => reportTemplatesApi.downloadTaggedTemplate(template.id),
    onSuccess: (blob) => saveBlob(blob, `${template.name} (tagged).docx`),
    onError: refuse,
  });

  const handleReplaceFile = (event: ChangeEvent<HTMLInputElement>) => {
    const file = event.target.files?.[0];
    event.target.value = "";
    if (!file) return;
    const refusal = templateFileRefusal(file);
    if (refusal) {
      toast.error(`${refusal.title}. ${refusal.line}`);
      return;
    }
    replace.mutate(file);
  };

  const reading = isBeingRead(template.readStatus);
  const read = template.readStatus === "read";
  const draft = template.status === "draft";
  const blockedBy = draft ? publishBlockedBy(template) : null;
  const pending =
    change.isPending ||
    changePart.isPending ||
    confirmPart.isPending ||
    keepChoice.isPending ||
    saveRating.isPending ||
    changeRepeat.isPending ||
    decideLeftovers.isPending ||
    publish.isPending ||
    readAgain.isPending ||
    replace.isPending;
  const labelOfField = new Map(template.fields.map((field) => [field.key, field.label]));
  const updated = formatInstantDate(template.updatedAt);

  return (
    <>
      <input
        ref={replaceInput}
        type="file"
        accept={WORD_FILES}
        aria-label="Choose the new Word file"
        className="hidden"
        onChange={handleReplaceFile}
      />
      <div className="mb-[18px] flex flex-wrap items-start gap-3">
        <div className="min-w-0 flex-[1_1_360px]">
          <ReportTemplatesBackLink />
          <div className="flex flex-wrap items-center gap-2">
            <h1 className="type-title">{template.name}</h1>
            <TemplateStatusPill status={template.status} />
            {template.isDefault && <TemplatePill tone="accent">Default</TemplatePill>}
          </div>
          <div className="mt-1 font-mono text-note text-u-text3">
            {template.fileName}
            {updated && ` · updated ${updated}`}
          </div>
        </div>
        <div className="flex flex-wrap items-center gap-2">
          <Button
            size="sm"
            variant="secondary"
            disabled={!read}
            loading={preview.isPending}
            onClick={() => preview.mutate()}
          >
            <Icon d={ICONS.eye} size={13} />
            Preview
          </Button>
          <Button size="sm" variant="secondary" disabled={!read} loading={tagged.isPending} onClick={() => tagged.mutate()}>
            <Icon d={ICONS.download} size={13} />
            Download tagged template
          </Button>
          <Button
            size="sm"
            variant="secondary"
            disabled={pending}
            loading={replace.isPending}
            onClick={() => replaceInput.current?.click()}
          >
            <Icon d={ICONS.uploadCloud} size={13} />
            Replace file
          </Button>
          {draft && (
            <Button
              size="sm"
              disabled={blockedBy !== null || pending}
              loading={publish.isPending}
              aria-describedby={blockedBy ? "template-publish-reason" : undefined}
              onClick={() => publish.mutate()}
            >
              Publish
            </Button>
          )}
          {!draft && !template.isDefault && (
            <Button size="sm" loading={makeDefault.isPending} onClick={() => makeDefault.mutate()}>
              Make default
            </Button>
          )}
        </div>
      </div>
      {blockedBy && (
        <p id="template-publish-reason" className="-mt-2 mb-4 text-end font-mono text-note text-u-text3">
          {blockedBy}
        </p>
      )}

      {reading && (
        <div
          role="status"
          className="mb-4 flex items-center gap-2.5 rounded-u-card border border-u-border bg-u-raised px-4 py-3"
        >
          <Spinner />
          <span className="text-body text-u-text">
            {confidentialReportsWording.text("reportTemplateReviewPage.readingTheTemplateUsuallyUnder")}
          </span>
        </div>
      )}
      {template.readStatus === "failed" && (
        <TemplateRefusalNotice refusal={readFailureOf(template.readFailure)} className="mb-4" />
      )}

      {read && (
        <>
          <TemplateSummaryLines template={template} showToConfirm={draft} className="mb-1.5" />
          {template.fontWarnings.length > 0 && (
            <p className="mb-4 font-mono text-note text-u-text3">
              PDF: {template.fontWarnings.join(", ")} {template.fontWarnings.length === 1 ? "isn't" : "aren't"}{" "}
              installed for PDF output, so the PDF uses a close match. The Word file keeps{" "}
              {template.fontWarnings.length === 1 ? "it" : "them"}.
            </p>
          )}
          <TemplateWide template={template} onChange={(patchOf) => change.mutate(patchOf)} />
          {template.standardTags ? (
            <p className="mb-4 text-note text-u-text3">
              {confidentialReportsWording.text("reportTemplateReviewPage.thisFileCarriesStandardsOwn")}
            </p>
          ) : (
            <div className="flex flex-col gap-3">
              {template.sections.map((section, index) => (
                <section
                  key={`${section.title}-${index}`}
                  aria-label={section.title}
                  className="rounded-u-card border border-u-border bg-u-raised p-4"
                >
                  <div className="flex flex-wrap items-center gap-2">
                    <span className="type-heading text-u-text">{section.title}</span>
                    {section.repeats.map((repeat) => (
                      <TemplatePill key={repeat.id} tone="neutral">
                        ↻ {repeat.fieldLabel}
                      </TemplatePill>
                    ))}
                  </div>
                  {section.repeats
                    .filter((repeat) => repeat.flagged || repeat.examples > 0 || !repeat.filled)
                    .map((repeat) => (
                      <div key={repeat.id} className="mt-3">
                        <TemplateRepeatBlock
                          repeat={repeat}
                          pending={pending}
                          onChange={(keepExamples) => changeRepeat.mutate({ repeatId: repeat.id, keepExamples })}
                        />
                      </div>
                    ))}
                  {section.parts.length > 0 && (
                    <>
                      <div
                        className={cn("mt-3 hidden gap-x-3.5 px-3 type-summary-label text-u-text3 md:grid", PART_COLUMNS)}
                      >
                        <span>Template asks</span>
                        <span>Filled with</span>
                        <span>If empty</span>
                      </div>
                      <div className="mt-1.5 flex flex-col gap-1.5">
                        {section.parts.map((part, at) => {
                          const innermost = part.within.at(-1) ?? null;
                          const before = at === 0 ? null : (section.parts[at - 1].within.at(-1) ?? null);
                          return (
                            <PartWithGroup
                              key={part.id}
                              group={innermost && innermost !== before ? (labelOfField.get(innermost) ?? innermost) : null}
                              depth={part.within.length - 1}
                            >
                              <TemplatePartRow
                                template={template}
                                part={part}
                                pending={pending}
                                onChange={(edit) => changePart.mutate({ part, edit })}
                                onConfirm={() => confirmPart.mutate(part)}
                              />
                            </PartWithGroup>
                          );
                        })}
                      </div>
                    </>
                  )}
                  {section.choices.map((choice) => (
                    <div key={choice.id} className="mt-3">
                      <TemplateChoiceBlock
                        choice={choice}
                        pending={pending}
                        onKeep={(option) => keepChoice.mutate({ choiceId: choice.id, option })}
                      />
                    </div>
                  ))}
                </section>
              ))}
              {template.leftovers.length > 0 && (
                <TemplateLeftoversBlock
                  leftovers={template.leftovers}
                  pending={pending}
                  onDecide={(paragraphs, decision) => decideLeftovers.mutate({ paragraphs, decision })}
                />
              )}
              {template.rating && (
                <section aria-label="Rating scale" className="rounded-u-card border border-u-border bg-u-raised p-4">
                  <div className="mb-3 type-heading text-u-text">Competency ratings</div>
                  <TemplateRatingBlock
                    key={JSON.stringify([
                      template.rating.levels,
                      template.rating.bands,
                      template.rating.examples,
                      template.rating.flagged,
                    ])}
                    rating={template.rating}
                    pending={pending}
                    onSave={(levels, bands, examples) => saveRating.mutate({ levels, bands, examples })}
                  />
                </section>
              )}
            </div>
          )}
        </>
      )}

      {!template.taggedByHand && !reading && (
        <section
          aria-label="Something read wrong"
          className="mt-4 rounded-u-card border border-u-border bg-u-raised p-4"
        >
          <div className="type-heading text-u-text">Something read wrong?</div>
          <div className="mt-2 flex flex-wrap gap-2">
            <Input
              value={hint}
              maxLength={LONGEST_HINT}
              placeholder="e.g. the table on page 3 is the career history"
              aria-label="A hint for reading the template again"
              onChange={(event) => setHint(event.target.value)}
              className="min-w-0 flex-[1_1_280px]"
            />
            <Button
              size="md"
              variant="secondary"
              disabled={pending || (read && hint.trim() === "")}
              loading={readAgain.isPending}
              onClick={() => readAgain.mutate(hint)}
            >
              {read ? "Read again with this hint" : "Read it again"}
            </Button>
          </div>
          <p className="mt-2 text-note text-u-text3">
            {confidentialReportsWording.text("reportTemplateReviewPage.partsYouConfirmedStayAs")}
          </p>
        </section>
      )}
    </>
  );
}

function PartWithGroup({ group, depth, children }: { group: string | null; depth: number; children: ReactNode }) {
  return (
    <>
      {group && (
        <div
          className={cn(
            "mt-1.5 border-s-2 border-u-border-strong py-1 ps-2.5 font-mono text-meta text-u-text3",
            indentOf(depth),
          )}
        >
          ↻ {group}
        </div>
      )}
      {children}
    </>
  );
}

/** The report's language and the documents a report in it attaches by default, each kept as it is changed. */
function TemplateWide({
  template,
  onChange,
}: {
  template: ReportTemplate;
  onChange: (patchOf: (now: ReportTemplate) => ReportTemplateChange) => void;
}) {
  const languages = REPORT_LANGUAGES.some((language) => language.value === template.language)
    ? REPORT_LANGUAGES
    : [...REPORT_LANGUAGES, { value: template.language, label: template.language }];

  return (
    <div className="mb-4 flex flex-wrap gap-4 rounded-u-card border border-u-border bg-u-raised p-4">
      <div className="min-w-0 flex-[0_1_260px]">
        <Field label="Report language" hint={confidentialReportsWording.text("reportTemplateReviewPage.readFromTheBodyText")}>
          <Select
            density="compact"
            value={template.language}
            onChange={(event) => {
              const language = event.target.value;
              onChange(() => ({ language }));
            }}
          >
            {languages.map((language) => (
              <option key={language.value} value={language.value}>
                {language.label}
              </option>
            ))}
          </Select>
        </Field>
      </div>
      <div className="min-w-0 flex-[1_1_320px]">
        <span className="mb-1.5 block type-micro-label font-mono text-u-text3">Attach by default</span>
        <AttachmentCategoryTicks
          label="Attach by default"
          ticked={template.defaultAttachments}
          onChange={(ticked) =>
            onChange((now) => ({ defaultAttachments: rebased(template.defaultAttachments, ticked, now.defaultAttachments) }))
          }
        />
        <span className="mt-1.5 block font-mono text-meta text-u-text3">
          {confidentialReportsWording.text("reportTemplateReviewPage.addedUntouchedAtTheEnd")}
        </span>
      </div>
    </div>
  );
}
