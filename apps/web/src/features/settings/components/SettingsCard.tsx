import type { ReactNode } from "react";
import { Icon, ICONS } from "../../../components/layout/Icon";

/** A Data & retention card (`SettingsDataRetention.dc.html`): title, one line, controls, then Learn more and Save. */
export function SettingsCard({
  title,
  description,
  headerAction,
  learnMoreHref,
  footerAction,
  children,
}: {
  title: string;
  description: ReactNode;
  headerAction?: ReactNode;
  learnMoreHref: string;
  footerAction?: ReactNode;
  children?: ReactNode;
}) {
  return (
    <section aria-label={title} className="overflow-hidden rounded-u-card border border-u-border bg-u-raised">
      <div className="p-5">
        <div className="flex flex-wrap items-start gap-3">
          <div className="min-w-0 flex-1">
            <h2 className="text-body font-semibold text-u-text">{title}</h2>
            <p className="mt-0.5 max-w-[620px] font-mono text-meta text-u-text3">{description}</p>
          </div>
          {headerAction}
        </div>
        {children}
      </div>
      <div className="flex flex-wrap items-center gap-2.5 border-t border-u-border bg-u-surface px-5 py-2.5">
        <a
          href={learnMoreHref}
          target="_blank"
          rel="noopener noreferrer"
          className="inline-flex items-center gap-1.5 text-note font-medium text-u-accent hover:underline"
        >
          Learn more
          <Icon d={ICONS.externalLink} size={12} />
          <span className="sr-only">(opens in a new tab)</span>
        </a>
        {footerAction && <div className="ms-auto">{footerAction}</div>}
      </div>
    </section>
  );
}
