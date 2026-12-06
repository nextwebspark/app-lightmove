import { requestRevalidated } from "../apiClient";

/**
 * The published wording edits for the screens: restored from this browser's last copy before the first paint,
 * then revalidated at start, every five minutes and whenever the tab is shown again. A failed fetch keeps what is
 * held, and with nothing held every screen draws its shipped text. Public text, so the copy may sit in storage.
 */
const STORAGE_KEY = "lm.wording.v1";
const RECHECK_MS = 5 * 60 * 1000;
const FETCH_TIMEOUT_MS = 15 * 1000;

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

let inFlight: Promise<void> | null = null;
let queued: Promise<void> | null = null;

/**
 * One fetch at a time, so an older bundle never lands after a newer one. A call made while one runs gets one more
 * fetch after it, so a publish's own refresh never settles for an answer from before it.
 */
export function refreshWording(): Promise<void> {
  if (!inFlight) {
    inFlight = fetchWording().finally(() => {
      inFlight = null;
    });
    return inFlight;
  }
  queued ??= inFlight
    .catch(() => undefined)
    .then(() => {
      queued = null;
      return refreshWording();
    });
  return queued;
}

async function fetchWording(): Promise<void> {
  // A request that never settles would hold every later refresh behind it.
  const abandon = new AbortController();
  const timer = setTimeout(() => abandon.abort(), FETCH_TIMEOUT_MS);
  const answer = await requestRevalidated<WordingBundle>("/wording", tag, abandon.signal).finally(() =>
    clearTimeout(timer),
  );
  if (answer.notModified || !answer.body || (answer.tag !== null && answer.tag === tag)) return;
  apply(onlyTexts(answer.body.texts), answer.tag);
  if (answer.tag === null) return;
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
  const timer = window.setInterval(refreshWhenShown, RECHECK_MS);
  document.addEventListener("visibilitychange", refreshWhenShown);
  return () => {
    window.clearInterval(timer);
    document.removeEventListener("visibilitychange", refreshWhenShown);
  };
}

/** For tests: the shipped text again, with nothing held. */
export function resetWordingForTests(): void {
  inFlight = null;
  queued = null;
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
