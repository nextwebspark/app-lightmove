import { requestRevalidated } from "../apiClient";

/**
 * The published wording edits for the screens: restored from this browser's last copy before the first paint,
 * then revalidated at start, every five minutes and whenever the tab is shown again. A failed fetch keeps what is
 * held, and with nothing held every screen draws its shipped text. Public text, so the copy may sit in storage.
 */
const STORAGE_KEY = "lm.wording.v1";
const RECHECK_MS = 5 * 60 * 1000;

interface WordingBundle {
  version: number;
  texts: Record<string, string>;
}

interface StoredWording extends WordingBundle {
  tag: string;
}

let texts: Readonly<Record<string, string>> = {};
let tag: string | null = null;
let revision = 0;
const listeners = new Set<() => void>();

export function editedText(key: string): string | undefined {
  return Object.hasOwn(texts, key) ? texts[key] : undefined;
}

export function subscribeWording(listener: () => void): () => void {
  listeners.add(listener);
  return () => listeners.delete(listener);
}

/** Moves on every applied change, so a screen reading wording through the hook draws it again. */
export function wordingRevision(): number {
  return revision;
}

export function restoreStoredWording(): void {
  try {
    const raw = localStorage.getItem(STORAGE_KEY);
    if (!raw) return;
    const stored = JSON.parse(raw) as Partial<StoredWording>;
    if (typeof stored.tag === "string") apply(onlyTexts(stored.texts), stored.tag);
  } catch {
    // A copy that no longer reads is dropped; the next fetch writes a good one.
  }
}

export async function refreshWording(signal?: AbortSignal): Promise<void> {
  const answer = await requestRevalidated<WordingBundle>("/wording", tag, signal);
  if (answer.notModified || !answer.body || (answer.tag !== null && answer.tag === tag)) return;
  apply(onlyTexts(answer.body.texts), answer.tag);
  try {
    localStorage.setItem(STORAGE_KEY, JSON.stringify({ ...answer.body, tag: answer.tag }));
  } catch {
    // Storage full or refused: the edits still serve for this visit.
  }
}

/** Keeps the edits current until the returned function stops it. */
export function startWordingRefresh(): () => void {
  const refreshQuietly = () => void refreshWording().catch(() => undefined);
  const refreshWhenShown = () => {
    if (document.visibilityState === "visible") refreshQuietly();
  };
  refreshQuietly();
  const timer = window.setInterval(refreshQuietly, RECHECK_MS);
  document.addEventListener("visibilitychange", refreshWhenShown);
  return () => {
    window.clearInterval(timer);
    document.removeEventListener("visibilitychange", refreshWhenShown);
  };
}

/** For tests: the shipped text again, with nothing held. */
export function resetWordingForTests(): void {
  apply({}, null);
}

/** Anything but a string is dropped: a bad value would otherwise fail every screen on every load, kept in storage. */
function onlyTexts(value: unknown): Record<string, string> {
  if (!value || typeof value !== "object") return {};
  return Object.fromEntries(Object.entries(value).filter((entry): entry is [string, string] => typeof entry[1] === "string"));
}

function apply(next: Record<string, string>, nextTag: string | null): void {
  texts = Object.freeze({ ...next });
  tag = nextTag;
  revision += 1;
  listeners.forEach((listener) => listener());
}
