import { useQuery } from "@tanstack/react-query";
import { useState } from "react";
import { useAuth } from "../../auth/AuthProvider";
import * as authApi from "../../auth/api/authApi";
import { isPureClient } from "../../auth/roles";
import { canRunCaptureExtension, CAPTURE_STORE_URL, isCaptureExtensionInstalled } from "./captureExtension";

/**
 * Where this person stands with UNCAVA Capture. `unavailable` is a browser that cannot run it (a phone, Safari,
 * Firefox) or a pure client, who has nothing to capture into: neither is ever offered it.
 */
export type CaptureExtensionStatus = "unavailable" | "checking" | "notInstalled" | "notConnected" | "connected";

export const CAPTURE_INSTALLED_KEY = ["captureExtension", "installed"] as const;

export function useCaptureExtension(): CaptureExtensionStatus {
  const { user } = useAuth();
  const [canRun] = useState(canRunCaptureExtension);
  const roles = user?.workspace?.roles;
  const enabled = canRun && roles !== undefined && !isPureClient(roles);

  // Asked again on coming back to the tab, which is how a card turns into Connect after the store tab installs it.
  const installed = useQuery({
    queryKey: CAPTURE_INSTALLED_KEY,
    queryFn: isCaptureExtensionInstalled,
    enabled,
    staleTime: 0,
    retry: false,
    refetchOnWindowFocus: true,
  });
  const sessions = useQuery({
    queryKey: authApi.SESSIONS_KEY,
    queryFn: () => authApi.listSessions(),
    enabled: enabled && installed.data === true,
    staleTime: 0,
    refetchOnWindowFocus: true,
  });

  if (!enabled) return "unavailable";
  if (installed.isPending) return "checking";
  if (!installed.data) return "notInstalled";
  if (sessions.isPending) return "checking";
  // A refused read tells nothing about the extension; asking someone to connect what may be connected is a nag.
  if (sessions.isError) return "connected";
  return sessions.data.some((session) => session.deviceKind === "EXTENSION") ? "connected" : "notConnected";
}

/** The store listing in a new tab. Coming back to the app asks the extension again. */
export function openCaptureStoreListing(): void {
  window.open(CAPTURE_STORE_URL, "_blank", "noopener,noreferrer");
}

/**
 * The connect page in a tab of its own: on pairing, the extension closes the tab it was handed from, which must not
 * be the one the consultant is working in.
 */
export function openCaptureConnectPage(): void {
  window.open("/extension/connect", "_blank", "noopener");
}

const SNOOZE_MS = 30 * 24 * 60 * 60 * 1000;
const snoozeKey = (userId: string) => `uncava.capturePrompt.snoozedUntil.${userId}`;

function snoozedUntil(userId: string | undefined): number {
  if (!userId) return 0;
  try {
    return Number(localStorage.getItem(snoozeKey(userId))) || 0;
  } catch {
    return 0;
  }
}

/** Home's Not now: the card stays away for 30 days, for this person on this browser. The account menu keeps the way in. */
export function useCapturePromptSnooze(): { isSnoozed: boolean; snooze: () => void } {
  const { user } = useAuth();
  const [until, setUntil] = useState(() => snoozedUntil(user?.id));
  const snooze = () => {
    const next = Date.now() + SNOOZE_MS;
    setUntil(next);
    if (!user?.id) return;
    try {
      localStorage.setItem(snoozeKey(user.id), String(next));
    } catch {
      // A browser refusing storage only means the card comes back next visit.
    }
  };
  return { isSnoozed: until > Date.now(), snooze };
}
