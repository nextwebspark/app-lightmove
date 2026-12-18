import { useAuth } from "../../features/auth/AuthProvider";
import {
  openCaptureConnectPage,
  openCaptureStoreListing,
  useCaptureExtension,
} from "../../features/extension/lib/useCaptureExtension";
import { useHelp } from "../../features/help/HelpProvider";
import { isPlatformStaff, PLATFORM_HOME } from "../../features/platform/platformSections";
import { useTheme } from "../../features/theme/useTheme";
import { ICONS } from "./Icon";

export interface AccountAction {
  key: "profile" | "security" | "theme" | "extension" | "help" | "platform" | "signOut";
  label: string;
  icon: string;
  /** A screen to go to; otherwise `onSelect` does the work. */
  to?: string;
  onSelect?: () => void;
  /** Set on a toggle: whether it is on. */
  checked?: boolean;
}

/** What the person can do about their own account — one list, drawn by the avatar's menu and by a phone's More. */
export function useAccountActions(): AccountAction[] {
  const { user, signOut } = useAuth();
  const { openHelp } = useHelp();
  const { theme, toggle } = useTheme();
  const capture = useCaptureExtension();
  return [
    { key: "profile", label: "Your profile", icon: ICONS.profile, to: "/settings/profile" },
    { key: "security", label: "Security", icon: ICONS.lock, to: "/settings/security" },
    { key: "theme", label: "Dark mode", icon: ICONS.moon, onSelect: toggle, checked: theme === "dark" },
    ...(capture === "notInstalled"
      ? [{ key: "extension", label: "Get Chrome extension", icon: ICONS.puzzle, onSelect: openCaptureStoreListing } satisfies AccountAction]
      : capture === "notConnected"
        ? [{ key: "extension", label: "Connect Chrome extension", icon: ICONS.puzzle, onSelect: openCaptureConnectPage } satisfies AccountAction]
        : []),
    { key: "help", label: "Help & shortcuts", icon: ICONS.help, onSelect: () => openHelp() },
    ...(isPlatformStaff(user)
      ? [{ key: "platform", label: "Platform", icon: ICONS.shield, to: PLATFORM_HOME } satisfies AccountAction]
      : []),
    { key: "signOut", label: "Sign out", icon: ICONS.signOut, onSelect: () => void signOut() },
  ];
}
