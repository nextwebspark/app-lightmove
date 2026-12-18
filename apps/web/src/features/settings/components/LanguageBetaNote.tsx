import type { ReactNode } from "react";
import { Icon, ICONS } from "../../../components/layout/Icon";

/** Under a picker holding a Beta language: it was translated by AI, and how a wrong word is flagged. */
export function LanguageBetaNote({ children }: { children: ReactNode }) {
  return (
    <p className="mt-2.5 flex items-start gap-2 rounded-u-control border border-u-border bg-u-surface px-3 py-2.5 text-note text-u-text2">
      <Icon d={ICONS.info} size={14} className="mt-0.5 flex-none text-u-text3" />
      <span>{children}</span>
    </p>
  );
}
