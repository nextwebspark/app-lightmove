import { useMutation, useQuery, useQueryClient } from "@tanstack/react-query";
import { useRef, useState, type ChangeEvent, type ReactNode } from "react";
import { Link, useParams } from "react-router-dom";
import { Icon, ICONS } from "../../../components/layout/Icon";
import { Button, CardsSkeleton, Input, Select, Spinner, useToast } from "../../../components/ui";
import { CheckBox } from "../../../components/ui/FilterCheckRow";
import { cn } from "../../../lib/cn";
import { codeOf, messageFor } from "../../../lib/errorCodes";
import { saveBlob } from "../../../lib/saveBlob";
import type { PersonDocumentCategory } from "../../candidates/api/types";
import { DOCUMENT_CATEGORIES } from "../../candidates/lib/documents";
import * as reportSettingsApi from "../api/reportSettingsApi";
import * as reportTemplatesApi from "../api/reportTemplatesApi";
import type { ReportTemplate, ReportTemplateChange, TemplatePart, TemplatePartChange } from "../api/types";
import { TemplateChoiceBlock } from "../components/TemplateChoiceBlock";
import { PART_COLUMNS, TemplatePartRow } from "../components/TemplatePartRow";
import { TemplatePill, TemplateStatusPill } from "../components/TemplatePills";
import { TemplateRatingBlock } from "../components/TemplateRatingBlock";
import {
  countOfParts,
  isBeingRead,
  notUnderstoodOf,
  publishBlockedBy,
  readFailureOf,
  REPORT_LANGUAGES,
} from "../lib/reportTemplates";
import { REPORT_TEMPLATES_PATH } from "./StandardBrandingPage";

const POLL_MS = 2000;
const LONGEST_HINT = 500;
const WORD_FILES = ".docx,application/vnd.openxmlformats-officedocument.wordprocessingml.document";
const ATTACHABLE_CATEGORIES = DOCUMENT_CATEGORIES.filter((category) => category.value !== "confidential_report");

/**
 * Settings → Confidential report templates → an uploaded template's field review (`SettingsReportTemplatesReview
 * .dc.html`): what reading it found, grouped by the template's own sections, each change kept the moment it is made.
 * Publish waits until nothing is flagged.
 */
export function ReportTemplateReviewPage() {
  const { templateId = "" } = useParams();
  const template = useQuery({
    queryKey: reportTemplatesApi.reportTemplateKey(templateId),
    queryFn: ({ signal }) => reportTemplatesApi.getReportTemplate(templateId, signal),
    refetchInterval: (query) => (isBeingRead(query.state.data?.readStatus) ? POLL_MS : false),
  });

  if (template.isError) {
    return (
      <>
        <BackLink />
        <p className="text-note text-u-text3">{messageFor(template.error)}</p>
      </>
    );
  }
  if (template.isPending) {
    return <CardsSkeleton />;
  }
  return <TemplateReview template={template.data} />;
}

function BackLink() {
  return (
    <Link
      to={REPORT_TEMPLATES_PATH}
      className="mb-2 inline-flex items-center gap-1.5 text-note font-medium text-u-text3 hover:text-u-text"
    >
      ← Confidential report templates
    </Link>
  );
}

function TemplateReview({ template }: { template: ReportTemplate }) {
  const queryClient = useQueryClient();
  const toast = useToast();
  const replaceInput = useRef<HTMLInputElement>(null);
  const [hint, setHint] = useState("");
  const settings = useQuery({
    queryKey: reportSettingsApi.REPORT_SETTINGS_KEY,
    queryFn: ({ signal }) => reportSettingsApi.getReportSettings(signal),
  });
  const key = reportTemplatesApi.reportTemplateKey(template.id);

  const keep = (next: ReportTemplate) => {
    queryClient.setQueryData(key, next);
    void queryClient.invalidateQueries({ queryKey: reportTemplatesApi.REPORT_TEMPLATES_KEY, exact: true });
  };
  const refuse = (error: unknown) => {
    toast.error(messageFor(error));
    const code = codeOf(error);
    if (code === "REPORT_TEMPLATE_STALE" || code === "REPORT_TEMPLATE_BEING_READ") {
      void queryClient.invalidateQueries({ queryKey: key });
    }
  };

  const change = useMutation({
    mutationFn: (patch: ReportTemplateChange) => reportTemplatesApi.changeReportTemplate(template.id, patch),
    onSuccess: keep,
    onError: refuse,
  });
  const changePart = useMutation({
    mutationFn: ({ part, next }: { part: TemplatePart; next: TemplatePartChange }) =>
      reportTemplatesApi.changeTemplatePart(template.id, part.id, next),
    onSuccess: keep,
    onError: refuse,
  });
  const confirmPart = useMutation({
    mutationFn: (part: TemplatePart) => reportTemplatesApi.confirmTemplatePart(template.id, part.id, template.version),
    onSuccess: keep,
    onError: refuse,
  });
  const keepChoice = useMutation({
    mutationFn: ({ choiceId, option }: { choiceId: string; option: number }) =>
      reportTemplatesApi.changeTemplateChoice(template.id, choiceId, template.version, option),
    onSuccess: keep,
    onError: refuse,
  });
  const saveRating = useMutation({
    mutationFn: ({ bands, examples }: { bands: number[]; examples: boolean }) =>
      reportTemplatesApi.changeTemplateRating(template.id, template.version, bands, examples),
    onSuccess: keep,
    onError: refuse,
  });
  const publish = useMutation({
    mutationFn: () => reportTemplatesApi.publishReportTemplate(template.id, template.version),
    onSuccess: (published) => {
      keep(published);
      toast(`${published.name} is published: researchers can create reports in it`);
    },
    onError: refuse,
  });
  const makeDefault = useMutation({
    mutationFn: () => reportTemplatesApi.makeDefaultTemplate(template.id),
    onSuccess: () => {
      void queryClient.invalidateQueries({ queryKey: key });
      void queryClient.invalidateQueries({ queryKey: reportTemplatesApi.REPORT_TEMPLATES_KEY, exact: true });
      toast(`${template.name} is now the default for new reports`);
    },
    onError: refuse,
  });
  const readAgain = useMutation({
    mutationFn: () => reportTemplatesApi.readTemplateAgain(template.id, template.version, hint),
    onSuccess: (next) => {
      keep(next);
      setHint("");
      toast("Reading the template again with your hint. Parts you confirmed stay as they are.");
    },
    onError: refuse,
  });
  const replace = useMutation({
    mutationFn: (file: File) => reportTemplatesApi.replaceTemplateFile(template.id, file),
    onSuccess: (next) => {
      keep(next);
      toast("The new file is being read. What you confirmed carries over where the same part is found.");
    },
    onError: refuse,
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
    if (file) replace.mutate(file);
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
    publish.isPending ||
    readAgain.isPending ||
    replace.isPending;
  const repeatLabels = new Map(template.fields.map((field) => [field.key, field.label]));
  const depthOf = (repeat: string | null) => {
    let depth = 0;
    for (let at = repeat; at; at = template.fields.find((field) => field.key === at)?.repeat ?? null) depth++;
    return depth;
  };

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
          <BackLink />
          <div className="flex flex-wrap items-center gap-2">
            <h1 className="type-title">{template.name}</h1>
            <TemplateStatusPill status={template.status} />
            {template.isDefault && <TemplatePill tone="accent">Default</TemplatePill>}
          </div>
          <div className="mt-1 font-mono text-note text-u-text3">
            {template.fileName} · version {template.versionNo}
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
            Reading the template… Usually under a minute. What it finds appears here.
          </span>
        </div>
      )}
      {template.readStatus === "failed" && (
        <div
          role="alert"
          className="mb-4 rounded-u-card border border-u-offlimits/40 bg-u-offlimits-tint px-4 py-3"
        >
          <div className="text-body font-medium text-u-text">{readFailureOf(template.readFailure).title}</div>
          <div className="mt-1 text-note text-u-text2">{readFailureOf(template.readFailure).line}</div>
        </div>
      )}

      {read && (
        <>
          <Summary template={template} />
          <TemplateWide template={template} pending={pending} onChange={(patch) => change.mutate(patch)} />
          {template.standardTags ? (
            <p className="mb-4 text-note text-u-text3">
              This file carries Standard's own tags, so it is filled as Standard is: nothing here to confirm.
            </p>
          ) : (
            <div className="flex flex-col gap-3">
              {template.sections.map((section, index) => {
                let previous: string | null = null;
                return (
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
                          {section.parts.map((part) => {
                            const group = part.repeat !== previous && part.repeat ? part.repeat : null;
                            previous = part.repeat;
                            const depth = depthOf(part.repeat);
                            return (
                              <PartWithGroup
                                key={part.id}
                                group={group ? (repeatLabels.get(group) ?? group) : null}
                                depth={depth}
                              >
                                <TemplatePartRow
                                  template={template}
                                  part={part}
                                  depth={depth}
                                  pending={pending}
                                  onChange={(next) => changePart.mutate({ part, next })}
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
                );
              })}
              {template.rating && (
                <section aria-label="Rating scale" className="rounded-u-card border border-u-border bg-u-raised p-4">
                  <div className="mb-3 type-heading text-u-text">Competency ratings</div>
                  <TemplateRatingBlock
                    key={`${template.version}`}
                    rating={template.rating}
                    pending={pending}
                    onSave={(bands, examples) => saveRating.mutate({ bands, examples })}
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
              onClick={() => readAgain.mutate()}
            >
              {read ? "Read again with this hint" : "Read it again"}
            </Button>
          </div>
          <p className="mt-2 text-note text-u-text3">
            Parts you confirmed stay as they are. Or fix it in Word: download the tagged template, change the tags, and
            replace the file. A tagged file is used as it is, without reading it again.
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
            GROUP_INDENTS[Math.min(Math.max(depth - 1, 0), GROUP_INDENTS.length - 1)],
          )}
        >
          ↻ {group}
        </div>
      )}
      {children}
    </>
  );
}

const GROUP_INDENTS = ["", "ms-[18px]", "ms-[36px]"];

function Summary({ template }: { template: ReportTemplate }) {
  const notUnderstood = notUnderstoodOf(template);
  return (
    <div className="mb-4 flex flex-wrap gap-x-4 gap-y-1.5">
      <Chip tone="direct">{countOfParts(template.filled)} filled from the CV, the record and the assessment</Chip>
      {notUnderstood > 0 && (
        <Chip tone="offlimits">
          {countOfParts(notUnderstood)} not understood, kept as the template has {notUnderstood === 1 ? "it" : "them"}
        </Chip>
      )}
      {template.status === "draft" && template.unconfirmed > 0 && (
        <Chip tone="inferred">{countOfParts(template.unconfirmed)} to confirm before publishing</Chip>
      )}
      {template.fontWarnings.length > 0 && (
        <span className="w-full font-mono text-note text-u-text3">
          PDF: {template.fontWarnings.join(", ")} {template.fontWarnings.length === 1 ? "isn't" : "aren't"} installed
          for PDF output, so the PDF uses a close match. The Word file keeps{" "}
          {template.fontWarnings.length === 1 ? "it" : "them"}.
        </span>
      )}
    </div>
  );
}

const CHIP_DOTS = { direct: "bg-u-direct", offlimits: "bg-u-offlimits", inferred: "bg-u-inferred" } as const;

function Chip({ tone, children }: { tone: keyof typeof CHIP_DOTS; children: ReactNode }) {
  return (
    <span className="inline-flex items-center gap-2 text-body text-u-text2">
      <span aria-hidden="true" className={cn("size-[7px] flex-none rounded-full", CHIP_DOTS[tone])} />
      {children}
    </span>
  );
}

/** The report's language and the documents a report in it attaches by default, each kept as it is changed. */
function TemplateWide({
  template,
  pending,
  onChange,
}: {
  template: ReportTemplate;
  pending: boolean;
  onChange: (patch: ReportTemplateChange) => void;
}) {
  const languages = REPORT_LANGUAGES.some((language) => language.value === template.language)
    ? REPORT_LANGUAGES
    : [...REPORT_LANGUAGES, { value: template.language, label: template.language }];
  const toggle = (category: PersonDocumentCategory) =>
    onChange({
      defaultAttachments: template.defaultAttachments.includes(category)
        ? template.defaultAttachments.filter((ticked) => ticked !== category)
        : [...template.defaultAttachments, category],
    });

  return (
    <div className="mb-4 flex flex-wrap gap-4 rounded-u-card border border-u-border bg-u-raised p-4">
      <label className="min-w-0 flex-[0_1_260px]">
        <span className="mb-1 block type-micro-label font-mono text-u-text3">Report language</span>
        <Select
          density="compact"
          value={template.language}
          disabled={pending}
          onChange={(event) => onChange({ language: event.target.value })}
        >
          {languages.map((language) => (
            <option key={language.value} value={language.value}>
              {language.label}
            </option>
          ))}
        </Select>
        <span className="mt-1 block text-note text-u-text3">
          Read from the body text. What the AI writes is in this language.
        </span>
      </label>
      <div className="min-w-0 flex-[1_1_320px]">
        <span className="mb-1 block type-micro-label font-mono text-u-text3">Attach by default</span>
        <div className="flex flex-wrap gap-x-[18px] gap-y-2">
          {ATTACHABLE_CATEGORIES.map((category) => {
            const ticked = template.defaultAttachments.includes(category.value);
            return (
              <button
                key={category.value}
                type="button"
                role="checkbox"
                aria-checked={ticked}
                disabled={pending}
                onClick={() => toggle(category.value)}
                className="inline-flex items-center gap-2 py-0.5 text-body text-u-text"
              >
                <CheckBox checked={ticked} />
                {category.label}
              </button>
            );
          })}
        </div>
        <span className="mt-1 block text-note text-u-text3">
          Added untouched at the end of the PDF; the researcher can change them on each report.
        </span>
      </div>
    </div>
  );
}
