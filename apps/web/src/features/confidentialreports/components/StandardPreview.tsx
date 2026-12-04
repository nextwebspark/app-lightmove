import type { ReactNode } from "react";

/** Which logo the report draws, and its picture: a print logo alone, the workspace logo beside the name, or none. */
export type PreviewLogo = { kind: "print"; src: string } | { kind: "workspace"; src: string } | { kind: "none" };

export interface StandardPreviewProps {
  accent: string;
  showCreditLine: boolean;
  logo: PreviewLogo;
  firmName: string;
  /** "Group Finance · Northwind" — the business unit or client, then the firm. */
  clientLine: string;
  consultantName: string;
  consultantLines: string[];
  date: string;
}

const BARS: readonly [string, number][] = [
  ["Strategic leadership", 80],
  ["Stakeholder influence", 60],
  ["Change management", 70],
  ["Capital markets", 90],
];

/**
 * The cover and the last page of a Standard report on the fictional candidate, drawn small in the branding on screen
 * (`SettingsReportTemplates.dc.html`, Standard preview). Each page is laid out at twice the size it is shown and scaled
 * down, so it keeps the type scale's sizes rather than inventing smaller ones.
 */
export function StandardPreview(props: StandardPreviewProps) {
  return (
    <div className="flex justify-center gap-3.5">
      <Page caption="Cover">
        <LogoMark {...props} />
        <div className="mt-[116px] h-1 w-[52px]" style={{ backgroundColor: props.accent }} />
        <div className="mt-3 type-tag" style={{ color: props.accent }}>
          Confidential report
        </div>
        <div className="mt-2 text-title font-bold text-u-paper-ink">Chief Financial Officer</div>
        <div className="mt-1.5 text-meta text-u-paper-muted">{props.clientLine}</div>
        <div className="mt-7 text-lead font-semibold text-u-paper-ink">Alex Morgan</div>
        <div className="absolute inset-x-6 bottom-6 border-t border-u-paper-rule pt-2 text-eyebrow text-u-paper-muted">
          {props.date} · Prepared by {props.consultantName}
        </div>
      </Page>
      <Page caption="Last page">
        <SectionTitle accent={props.accent}>Competency assessment</SectionTitle>
        <div className="mt-3.5 flex flex-col gap-3">
          {BARS.map(([label, percent]) => (
            <div key={label}>
              <div className="text-eyebrow text-u-paper-ink-2">{label}</div>
              <div className="mt-1 h-1.5 rounded-sm bg-u-paper-track">
                <div
                  className="h-1.5 rounded-sm"
                  style={{
                    width: `${percent}%`,
                    backgroundColor: props.accent,
                  }}
                />
              </div>
            </div>
          ))}
        </div>
        <div className="mt-7">
          <SectionTitle accent={props.accent}>Your consultant</SectionTitle>
        </div>
        <div className="mt-2.5 text-meta font-semibold text-u-paper-ink">{props.consultantName}</div>
        {props.consultantLines.map((line) => (
          <div key={line} className="text-eyebrow text-u-paper-muted">
            {line}
          </div>
        ))}
        {props.showCreditLine && (
          <div className="absolute inset-x-0 bottom-4 text-center text-eyebrow text-u-paper-faint">
            Prepared with Uncava
          </div>
        )}
      </Page>
    </div>
  );
}

function Page({ caption, children }: { caption: string; children: ReactNode }) {
  return (
    <figure className="m-0 flex flex-col items-center gap-1.5">
      <div
        aria-label={`${caption}, drawn small`}
        role="img"
        className="h-[212px] w-[150px] overflow-hidden rounded-sm shadow-u-e2"
      >
        <div className="relative h-[424px] w-[300px] origin-top-left scale-50 bg-u-paper px-6 py-7">{children}</div>
      </div>
      <figcaption className="font-mono text-meta text-u-text3">{caption}</figcaption>
    </figure>
  );
}

function SectionTitle({ accent, children }: { accent: string; children: ReactNode }) {
  return (
    <>
      <div className="type-tag" style={{ color: accent }}>
        {children}
      </div>
      <div className="mt-1.5 h-0.5 opacity-50" style={{ backgroundColor: accent }} />
    </>
  );
}

function LogoMark({ logo, firmName, accent }: StandardPreviewProps) {
  if (logo.kind === "print") {
    return <img src={logo.src} alt="" className="h-[30px] w-auto max-w-[160px] object-contain" />;
  }
  if (logo.kind === "workspace") {
    return (
      <span className="flex items-center gap-2">
        <img src={logo.src} alt="" className="size-7 object-contain" />
        <span className="text-meta font-bold text-u-paper-ink">{firmName}</span>
      </span>
    );
  }
  return (
    <span className="type-tag" style={{ color: accent }}>
      {firmName}
    </span>
  );
}
