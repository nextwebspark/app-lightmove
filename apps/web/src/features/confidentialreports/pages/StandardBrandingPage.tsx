import { useMutation, useQuery, useQueryClient } from "@tanstack/react-query";
import { useRef, useState, type ChangeEvent, type ReactNode } from "react";
import { useNavigate } from "react-router-dom";
import { Icon, ICONS } from "../../../components/layout/Icon";
import { Button, CardsSkeleton, Input, Toggle, useToast } from "../../../components/ui";
import { useRadioGroupKeys } from "../../../components/ui/useRadioGroupKeys";
import { cn } from "../../../lib/cn";
import { formatDate } from "../../../lib/datetime";
import { messageFor, messageForCode } from "../../../lib/errorCodes";
import { saveBlob } from "../../../lib/saveBlob";
import { useAuth } from "../../auth/AuthProvider";
import type { PersonDocumentCategory } from "../../candidates/api/types";
import * as reportSettingsApi from "../api/reportSettingsApi";
import * as reportTemplatesApi from "../api/reportTemplatesApi";
import type { ReportSettings } from "../api/types";
import { AttachmentCategoryTicks } from "../components/AttachmentCategoryTicks";
import { ReportTemplatesBackLink } from "../components/ReportTemplatesBackLink";
import { StandardPreview, type PreviewLogo } from "../components/StandardPreview";
import { TemplatePill } from "../components/TemplatePills";
import { ACCENT_SWATCHES, contrastOnWhite, MIN_PRINT_CONTRAST, normalisedAccent } from "../lib/accentColour";
import { REPORT_TEMPLATES_PATH } from "../lib/reportTemplates";
import { usePrintLogoUrl } from "../lib/usePrintLogoUrl";
import { confidentialReportsWording } from "../wording";

const MAX_PRINT_LOGO_BYTES = 2 * 1024 * 1024;

/**
 * Settings → Confidential report templates → Standard → Branding (`SettingsReportTemplates.dc.html`). A print logo is
 * kept the moment it is uploaded; the colours, the credit line and the default attachments wait for Save branding.
 */
export function StandardBrandingPage() {
  const settings = useQuery({
    queryKey: reportSettingsApi.REPORT_SETTINGS_KEY,
    queryFn: ({ signal }) => reportSettingsApi.getReportSettings(signal),
  });

  if (settings.isError) {
    return <p className="text-note text-u-text3">{messageFor(settings.error)}</p>;
  }
  if (settings.isPending) {
    return <CardsSkeleton />;
  }
  return <BrandingForm saved={settings.data} />;
}

function BrandingForm({ saved }: { saved: ReportSettings }) {
  const queryClient = useQueryClient();
  const toast = useToast();
  const navigate = useNavigate();
  const { user } = useAuth();
  const [accentDraft, setAccentDraft] = useState<string | null>(null);
  const [creditLineDraft, setCreditLineDraft] = useState<boolean | null>(null);
  const [attachDraft, setAttachDraft] = useState<PersonDocumentCategory[] | null>(null);
  const fileInput = useRef<HTMLInputElement>(null);

  const accentText = accentDraft ?? saved.accentColour;
  const showCreditLine = creditLineDraft ?? saved.showCreditLine;
  const defaultAttachments = attachDraft ?? saved.defaultAttachments;
  const accent = normalisedAccent(accentText);
  const chosenSwatch = ACCENT_SWATCHES.findIndex((swatch) => swatch.hex === accent);
  const swatchKeys = useRadioGroupKeys(
    ACCENT_SWATCHES.map((swatch) => swatch.hex),
    chosenSwatch < 0 ? null : ACCENT_SWATCHES[chosenSwatch].hex,
    setAccentDraft,
  );
  const shownAccent = accent ?? saved.accentColour;
  const contrast = contrastOnWhite(shownAccent);
  const branding = { accentColour: shownAccent, showCreditLine };
  const changed =
    accent !== saved.accentColour ||
    showCreditLine !== saved.showCreditLine ||
    !sameCategories(defaultAttachments, saved.defaultAttachments);
  const printLogoUrl = usePrintLogoUrl(saved.printLogo ? (saved.updatedAt ?? "saved") : null);
  const workspaceLogoUrl = user?.workspace?.company?.logoUrl ?? null;
  const firmName = user?.workspace?.name ?? "";

  const templates = useQuery({
    queryKey: reportTemplatesApi.REPORT_TEMPLATES_KEY,
    queryFn: ({ signal }) => reportTemplatesApi.listReportTemplates(signal),
  });
  const standardIsDefault = templates.isSuccess && !templates.data.some((template) => template.isDefault);

  const afterChange = (next: ReportSettings) => queryClient.setQueryData(reportSettingsApi.REPORT_SETTINGS_KEY, next);

  const save = useMutation({
    mutationFn: () => reportSettingsApi.putReportSettings({ ...branding, defaultAttachments }),
    onSuccess: (next) => {
      afterChange(next);
      setAccentDraft(null);
      setCreditLineDraft(null);
      setAttachDraft(null);
      toast(confidentialReportsWording.text("standardBrandingPage.brandingSavedToast"));
    },
    onError: (error) => toast.error(messageFor(error)),
  });
  const upload = useMutation({
    mutationFn: (file: File) => reportSettingsApi.uploadPrintLogo(file),
    onSuccess: (next) => {
      afterChange(next);
      toast(confidentialReportsWording.text("standardBrandingPage.printLogoUploadedToast"));
    },
    onError: (error) => toast.error(messageFor(error)),
  });
  const removeLogo = useMutation({
    mutationFn: () => reportSettingsApi.removePrintLogo(),
    onSuccess: (next) => {
      afterChange(next);
      toast(confidentialReportsWording.text("standardBrandingPage.reportsUseTheWorkspaceLogoToast"));
    },
    onError: (error) => toast.error(messageFor(error)),
  });
  const preview = useMutation({
    mutationFn: () => reportSettingsApi.downloadPreview(branding, saved.pdfPreview ? "pdf" : "docx"),
    onSuccess: (blob) => saveBlob(blob, `Confidential report preview.${saved.pdfPreview ? "pdf" : "docx"}`),
    onError: (error) => toast.error(messageFor(error)),
  });
  const startingPoint = useMutation({
    mutationFn: () => reportSettingsApi.downloadStandardStartingPoint(),
    onSuccess: (blob) => saveBlob(blob, "Standard confidential report.docx"),
    onError: (error) => toast.error(messageFor(error)),
  });

  const handleFile = (event: ChangeEvent<HTMLInputElement>) => {
    const file = event.target.files?.[0];
    event.target.value = "";
    if (!file) return;
    if (file.size > MAX_PRINT_LOGO_BYTES) {
      toast.error(messageForCode("REPORT_LOGO_TOO_LARGE"));
      return;
    }
    upload.mutate(file);
  };

  const logo: PreviewLogo =
    saved.printLogo && printLogoUrl
      ? { kind: "print", src: printLogoUrl }
      : !saved.printLogo && saved.workspaceLogo && workspaceLogoUrl
        ? { kind: "workspace", src: workspaceLogoUrl }
        : { kind: "none" };
  const logoCopy = saved.printLogo
    ? {
        title: saved.printLogo.fileName,
        line: saved.printLogo.contentType === "image/png"
          ? confidentialReportsWording.text("standardBrandingPage.pxPngUsedOnConfidential", {
            widthPx: saved.printLogo.widthPx,
            heightPx: saved.printLogo.heightPx,
          })
          : confidentialReportsWording.text("standardBrandingPage.pxJpegUsedOnConfidential", {
            widthPx: saved.printLogo.widthPx,
            heightPx: saved.printLogo.heightPx,
          }),
      }
    : saved.workspaceLogo
      ? {
          title: "Your workspace logo",
          line: confidentialReportsWording.text("standardBrandingPage.fromGeneralIfItLooks"),
        }
      : {
          title: "No logo",
          line: confidentialReportsWording.text("standardBrandingPage.theWorkspaceNameIsSet"),
        };

  return (
    <>
      <div className="mb-[18px] flex flex-wrap items-start gap-3">
        <div className="min-w-0 flex-[1_1_360px]">
          <ReportTemplatesBackLink />
          <div className="flex flex-wrap items-center gap-2">
            <h1 className="type-title">Standard</h1>
            <TemplatePill tone="neutral">Built in</TemplatePill>
            {standardIsDefault && <TemplatePill tone="accent">Default</TemplatePill>}
          </div>
          <p className="mt-1 max-w-[620px] font-mono text-note text-u-text3">
            {confidentialReportsWording.text("standardBrandingPage.uncavasLayoutInYourBranding")}
          </p>
        </div>
        <Button
          variant="secondary"
          size="sm"
          loading={startingPoint.isPending}
          title="The same layout as a tagged Word file, without the Prepared with Uncava line. Change it in Word and upload it as your own template."
          onClick={() => startingPoint.mutate()}
        >
          <Icon d={ICONS.download} size={14} />
          Download as a starting point
        </Button>
      </div>

      <div className="flex flex-wrap items-start gap-4">
        <div className="flex min-w-0 flex-[1_1_380px] flex-col gap-3">
          <section aria-label="Logo" className="rounded-u-card border border-u-border bg-u-raised p-4">
            <div className="type-heading text-u-text">Logo</div>
            <div className="mt-3 flex flex-wrap items-center gap-3">
              <span className="grid h-[52px] w-24 flex-none place-items-center overflow-hidden rounded-u-chip border border-u-border bg-u-paper">
                {logo.kind === "none" ? (
                  <span className="px-1.5 text-center type-tag" style={{ color: shownAccent }}>
                    {firmName}
                  </span>
                ) : (
                  <img src={logo.src} alt={firmName} className="max-h-9 max-w-20 object-contain" />
                )}
              </span>
              <div className="min-w-0 flex-[1_1_200px]">
                <div className="text-body font-medium text-u-text">{logoCopy.title}</div>
                <div className="mt-0.5 text-note text-u-text3">{logoCopy.line}</div>
              </div>
              <div className="flex flex-wrap items-center gap-3">
                {saved.printLogo && (
                  <button
                    type="button"
                    disabled={removeLogo.isPending}
                    onClick={() => removeLogo.mutate()}
                    className="text-note font-medium text-u-accent hover:underline disabled:opacity-60"
                  >
                    Use the workspace logo
                  </button>
                )}
                <Button
                  variant="secondary"
                  size="sm"
                  loading={upload.isPending}
                  onClick={() => fileInput.current?.click()}
                >
                  {saved.printLogo ? "Replace" : "Upload print logo"}
                </Button>
                <input
                  ref={fileInput}
                  type="file"
                  accept="image/png,image/jpeg"
                  aria-label="Print logo file"
                  className="hidden"
                  onChange={handleFile}
                />
              </div>
            </div>
            {saved.printLogo?.belowPrintWidth && (
              <Warning>
                {confidentialReportsWording.text("standardBrandingPage.thisLogoIsPxWide", {
                  widthPx: saved.printLogo.widthPx,
                })}
              </Warning>
            )}
            <div className="mt-2.5 font-mono text-meta text-u-text3">
              {confidentialReportsWording.text("standardBrandingPage.pngOrJpegUpTo")}
            </div>
          </section>

          <section aria-label="Accent colour" className="rounded-u-card border border-u-border bg-u-raised p-4">
            <div className="flex items-baseline gap-2.5">
              <span className="type-heading text-u-text">Accent colour</span>
              <span className="text-note text-u-text3">
                {confidentialReportsWording.text("standardBrandingPage.headingsRulesAndTheRating")}
              </span>
              <button
                type="button"
                onClick={() => setAccentDraft(saved.defaultAccentColour)}
                className="ms-auto text-note font-medium text-u-accent hover:underline"
              >
                Use the default
              </button>
            </div>
            <div className="mt-3 flex flex-wrap items-center gap-2.5">
              <div role="radiogroup" aria-label="Accent colour" className="flex gap-2" {...swatchKeys}>
                {ACCENT_SWATCHES.map((swatch, index) => {
                  const isChosen = index === chosenSwatch;
                  return (
                    <button
                      key={swatch.hex}
                      type="button"
                      role="radio"
                      aria-checked={isChosen}
                      tabIndex={index === Math.max(chosenSwatch, 0) ? 0 : -1}
                      aria-label={swatch.name}
                      title={`${swatch.name} · ${swatch.hex}`}
                      onClick={() => setAccentDraft(swatch.hex)}
                      className={cn(
                        "size-6 flex-none rounded-full border-2 border-u-surface",
                        isChosen ? "ring-2 ring-u-text" : "ring-1 ring-u-border-strong",
                      )}
                      style={{ backgroundColor: swatch.hex }}
                    />
                  );
                })}
              </div>
              <label
                className={cn(
                  "flex items-center gap-2 rounded-u-control border bg-u-surface px-2.5 py-1.5",
                  accent ? "border-u-border-strong" : "border-u-offlimits",
                )}
              >
                <span
                  aria-hidden="true"
                  className="size-3.5 flex-none rounded-sm"
                  style={{ backgroundColor: shownAccent }}
                />
                <Input
                  value={accentText}
                  onChange={(event) => setAccentDraft(event.target.value)}
                  aria-label="Accent colour, as hex"
                  maxLength={7}
                  className="w-[76px] border-none bg-transparent p-0 font-mono text-note"
                />
              </label>
            </div>
            {!accent && (
              <p role="alert" className="mt-2 text-note text-u-offlimits">
                {confidentialReportsWording.text("standardBrandingPage.enterAColourAsSix")}
              </p>
            )}
            {accent && contrast < MIN_PRINT_CONTRAST && (
              <Warning>
                {confidentialReportsWording.text("standardBrandingPage.againstWhiteHeadingsAndRating", {
                  contrast: contrast.toFixed(1),
                })}
              </Warning>
            )}
          </section>

          <section
            aria-label="Last page"
            className="flex items-start gap-2.5 rounded-u-card border border-u-border bg-u-raised p-4"
          >
            <Toggle
              checked={showCreditLine}
              onChange={setCreditLineDraft}
              label="Show Prepared with Uncava on the last page"
            />
            <span>
              <span className="block text-body font-medium text-u-text">
                {confidentialReportsWording.text("standardBrandingPage.showPreparedWithUncavaOn")}
              </span>
              <span className="mt-0.5 block text-note text-u-text3">
                {confidentialReportsWording.text("standardBrandingPage.aSmallLineAtThe")}
              </span>
            </span>
          </section>

          <section aria-label="Attach by default" className="rounded-u-card border border-u-border bg-u-raised p-4">
            <div className="type-heading text-u-text">Attach by default</div>
            <p className="mt-0.5 text-note text-u-text3">
              {confidentialReportsWording.text("standardBrandingPage.tickedOnEveryNewReport")}
            </p>
            <div className="mt-3">
              <AttachmentCategoryTicks
                label="Attach by default"
                ticked={defaultAttachments}
                onChange={setAttachDraft}
              />
            </div>
          </section>

          <div className="flex justify-end gap-2">
            <Button variant="secondary" size="md" onClick={() => navigate(REPORT_TEMPLATES_PATH)}>
              Cancel
            </Button>
            <Button size="md" loading={save.isPending} disabled={!accent || !changed} onClick={() => save.mutate()}>
              Save branding
            </Button>
          </div>
        </div>

        <section
          aria-label="Preview"
          className="min-w-0 flex-[0_1_360px] rounded-u-card border border-u-border bg-u-raised p-4 lg:sticky lg:top-0"
        >
          <div className="flex items-baseline gap-2">
            <span className="type-heading text-u-text">Preview</span>
            <span className="text-note text-u-text3">A fictional candidate</span>
            <button
              type="button"
              disabled={preview.isPending || !accent}
              onClick={() => preview.mutate()}
              className="ms-auto text-note font-medium text-u-accent hover:underline disabled:opacity-60"
            >
              {preview.isPending ? "Making the preview…" : "Download full preview"}
            </button>
          </div>
          <div className="mt-3.5">
            <StandardPreview
              accent={shownAccent}
              showCreditLine={showCreditLine}
              logo={logo}
              firmName={firmName}
              clientLine={`Group Finance · ${firmName}`}
              consultantName={user?.fullName ?? ""}
              consultantLines={[user?.title, [user?.email, user?.phone].filter(Boolean).join(" · ")].filter(
                (line): line is string => !!line,
              )}
              date={formatDate(new Date())}
            />
          </div>
          <p className="mt-3 text-note text-u-text3">
            {saved.pdfPreview
              ? confidentialReportsWording.text("standardBrandingPage.theFullPreviewIsA")
              : confidentialReportsWording.text("standardBrandingPage.theFullPreviewDownloadsAs")}
          </p>
        </section>
      </div>
    </>
  );
}

function sameCategories(a: readonly PersonDocumentCategory[], b: readonly PersonDocumentCategory[]): boolean {
  return a.length === b.length && a.every((category) => b.includes(category));
}

function Warning({ children }: { children: ReactNode }) {
  return (
    <div
      role="alert"
      className="mt-3 flex gap-2 rounded-u-control border border-u-signal bg-u-signal-tint px-2.5 py-2 text-note text-u-text2"
    >
      <span aria-hidden="true" className="flex-none text-u-signal">
        ⚠
      </span>
      <span>{children}</span>
    </div>
  );
}
