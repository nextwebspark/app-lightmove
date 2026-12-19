/**
 * Talking to UNCAVA Capture from a page of the app: whether this browser could run it, and whether it is installed.
 */

/**
 * The extension the app talks to: the EXTENSION_ID build arg (fallback in `vite.config.ts`). Must match the API's
 * `lightmove.web.cors-allowed-origins` `chrome-extension://` origin — see the extension README.
 */
export const CAPTURE_EXTENSION_ID = __EXTENSION_ID__;

/** The Chrome Web Store listing. Chrome installs an extension only from there, never from a web page. */
export const CAPTURE_STORE_URL = "https://chromewebstore.google.com/detail/uncava/joelooimldamcinajddgkdlehmmnhlmk";

/** Asked purely to find out whether the extension answers at all; it changes nothing. */
const PING = "ping";

/** What `chrome.runtime` looks like from a web page: present only when an extension exposes it. */
export interface PageAccessibleChromeRuntime {
  sendMessage: (
    extensionId: string,
    message: unknown,
    callback: (response?: { ok?: boolean; message?: string }) => void,
  ) => void;
  lastError?: { message?: string };
}

export function extensionChannel(): PageAccessibleChromeRuntime | null {
  const runtime = (window as { chrome?: { runtime?: PageAccessibleChromeRuntime } }).chrome?.runtime;
  return typeof runtime?.sendMessage === "function" ? runtime : null;
}

/** Whether Uncava Capture is installed and listening, asked with a message that changes nothing. */
export function extensionAnswers(runtime: PageAccessibleChromeRuntime): Promise<boolean> {
  return new Promise((resolve) => {
    try {
      runtime.sendMessage(CAPTURE_EXTENSION_ID, { kind: PING }, (response) => {
        resolve(!runtime.lastError && Boolean(response));
      });
    } catch {
      resolve(false);
    }
  });
}

export function isCaptureExtensionInstalled(): Promise<boolean> {
  const runtime = extensionChannel();
  return runtime ? extensionAnswers(runtime) : Promise.resolve(false);
}

interface NavigatorWithClientHints extends Navigator {
  userAgentData?: { mobile?: boolean };
}

/**
 * Desktop Chrome, Edge or another Chromium browser: the ones the Chrome Web Store installs into. `window.chrome` is
 * the Chromium tell — Safari and Firefox have none — and a phone's Chrome takes no extensions at all.
 */
export function canRunCaptureExtension(): boolean {
  if (typeof window === "undefined" || !("chrome" in window)) return false;
  const nav = navigator as NavigatorWithClientHints;
  if (nav.userAgentData?.mobile !== undefined) return !nav.userAgentData.mobile;
  return !/Mobi|Android|iPhone|iPad/i.test(nav.userAgent);
}
