import { formatInstantDate, formatTimeAgo } from "../../../lib/format";
import type { WebhookDelivery, WebhookEndpoint, WebhookEventType } from "../api/types";
import { webhooksWording } from "../wording";

/** What an endpoint may hear about, in `SettingsWebhooks.dc.html`'s order and words. */
export const WEBHOOK_EVENTS: readonly { type: WebhookEventType; note: string }[] = [
  { type: "candidate.status_changed", note: "An executive's status changed on a position. Never the note written with it." },
  { type: "candidate.added", note: "An executive was added to a position." },
  { type: "candidate.removed", note: "An executive was removed from a position." },
  { type: "company.stage_changed", note: "A company moved to another stage of a position." },
  { type: "position.created", note: "A position was opened." },
];

export const DEFAULT_EVENTS: readonly WebhookEventType[] = ["candidate.status_changed", "company.stage_changed"];

/** An absolute https address with a host: the shape the API accepts; where it resolves is checked on every send. */
export function isHttpsAddress(value: string): boolean {
  return /^https:\/\/[^\s/]+\.[^\s/]+/.test(value.trim());
}

const REASON_PHRASES: Record<number, string> = {
  200: "OK",
  201: "Created",
  202: "Accepted",
  204: "No Content",
  400: "Bad Request",
  401: "Unauthorized",
  403: "Forbidden",
  404: "Not Found",
  408: "Request Timeout",
  429: "Too Many Requests",
  500: "Internal Server Error",
  502: "Bad Gateway",
  503: "Service Unavailable",
  504: "Gateway Timeout",
};

const FAILURES: Record<string, string> = {
  TIMEOUT: "timed out after 10 seconds",
  UNREACHABLE: "could not connect",
  PRIVATE_ADDRESS: "not an address on the public internet",
};

/** "503 Service Unavailable", "timed out after 10 seconds": the answer, or why there was none. */
export function answerOf(statusCode: number | null, error: string | null): string | null {
  if (statusCode != null) {
    const phrase = REASON_PHRASES[statusCode];
    return phrase ? `${statusCode} ${phrase}` : `HTTP ${statusCode}`;
  }
  if (!error) return null;
  return FAILURES[error] ?? error.charAt(0).toLowerCase() + error.slice(1);
}

/** "Added by Yara Haddad on 2 Oct 2026 · 3 events". */
export function addedLineOf(endpoint: WebhookEndpoint): string {
  const by = endpoint.createdByName ? `Added by ${endpoint.createdByName} on ` : "Added on ";
  const events = `${endpoint.events.length} ${endpoint.events.length === 1 ? "event" : "events"}`;
  return `${by}${formatInstantDate(endpoint.createdAt) ?? ""} · ${events}`;
}

/** The row's second line: how its last delivery went. */
export function lastLineOf(endpoint: WebhookEndpoint, now: Date = new Date()): string {
  const answer = answerOf(endpoint.lastStatusCode, endpoint.lastError);
  if (endpoint.status === "DISABLED" && endpoint.consecutiveFailures > 0) {
    return [`Last ${endpoint.consecutiveFailures} deliveries failed`, answer].filter(Boolean).join(" · ");
  }
  if (!endpoint.lastDeliveryStatus || !endpoint.lastDeliveryAt) return "Nothing sent yet";
  const when = formatTimeAgo(endpoint.lastDeliveryAt, now);
  if (endpoint.lastDeliveryStatus === "DELIVERED") return ["Delivered " + when, answer].filter(Boolean).join(" · ");
  if (endpoint.lastDeliveryStatus === "FAILED") return ["Failed " + when, answer].filter(Boolean).join(" · ");
  return answer
    ? webhooksWording.text("webhooks.retryingLastAnswer", { answer })
    : webhooksWording.text("webhooks.sending");
}

/** "12 minutes ago · 6 tries · timed out after 10 seconds". */
export function deliveryLineOf(delivery: WebhookDelivery, now: Date = new Date()): string {
  const tries = delivery.attempts > 1 ? `${delivery.attempts} tries` : null;
  const last = answerOf(delivery.lastStatusCode, delivery.lastError);
  let outcome: string | null = last;
  if (delivery.status === "PENDING" || delivery.status === "SENDING") {
    outcome = delivery.attempts === 0 ? "waiting to send" : last ? `retrying · last answer ${last}` : "retrying";
  }
  return [formatTimeAgo(delivery.createdAt, now), tries, outcome].filter(Boolean).join(" · ");
}
