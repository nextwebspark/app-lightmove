import { ICONS } from "../../components/layout/Icon";
import type { PlatformAction, User } from "../auth/api/types";
import { TEMPLATE_LIBRARY_PATH } from "../templates/lib/labels";
import { EVALS_PATH } from "./evals/lib/evalLabels";
import { MIGRATIONS_PATH } from "./migrations/lib/migrationLabels";
import { PROMPTS_PATH } from "./prompts/lib/promptLabels";
import { SUBPROCESSORS_PATH } from "./subprocessors/lib/subprocessorLabels";
import { VARIABLES_PATH } from "./variables/lib/variableLabels";
import { WORDING_PATH } from "./wording/lib/wordingLabels";

export const PLATFORM_HOME = "/platform";

/**
 * The console's sections. One table drives the rail, the breadcrumb, the routes' guards and where `/platform`
 * opens, as `settingsSections` does for Settings. A section is added here with the page it draws.
 */
export interface PlatformSection {
  to: string;
  label: string;
  icon: string;
  /** The platform action its routes ask for. Presentation only: every platform endpoint re-reads the grant. */
  action: PlatformAction;
  /** Its list is a grid that takes the whole main area, as the Settings template grid does. */
  grid?: boolean;
  /** Its pages are drawn wider than a form: a table at its list. */
  wide?: boolean;
  /** The pages beneath its list are wider still: an editor beside a history. */
  workArea?: boolean;
}

export const PLATFORM_SECTIONS: readonly PlatformSection[] = [
  { to: TEMPLATE_LIBRARY_PATH, label: "Templates", icon: ICONS.position, action: "TEMPLATE_LIBRARY_MANAGE", grid: true },
  { to: VARIABLES_PATH, label: "Variables", icon: ICONS.sliders, action: "PLATFORM_SETTINGS_MANAGE", wide: true },
  { to: PROMPTS_PATH, label: "Prompts", icon: ICONS.file, action: "PROMPT_MANAGE", wide: true, workArea: true },
  { to: WORDING_PATH, label: "Wording", icon: ICONS.pencil, action: "WORDING_MANAGE", wide: true },
  { to: EVALS_PATH, label: "Evals", icon: ICONS.flask, action: "EVAL_RUN", wide: true },
  { to: SUBPROCESSORS_PATH, label: "Sub-processors", icon: ICONS.building, action: "SUBPROCESSOR_NOTICE_MANAGE", wide: true },
  { to: MIGRATIONS_PATH, label: "Migrations", icon: ICONS.importInto, action: "MIGRATION_MANAGE", wide: true },
];

/** Whether the person holds any platform action: what shows the Platform item and opens `/platform` at all. */
export function isPlatformStaff(user: User | null): boolean {
  return (user?.platformActions ?? []).length > 0;
}

export function visiblePlatformSections(user: User | null): PlatformSection[] {
  const held = user?.platformActions ?? [];
  return PLATFORM_SECTIONS.filter((section) => held.includes(section.action));
}

export function platformSectionOf(pathname: string): PlatformSection | undefined {
  return PLATFORM_SECTIONS.find((section) => pathname === section.to || pathname.startsWith(`${section.to}/`));
}
