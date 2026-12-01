/** Settings → Webhooks (`docs/webhooks.md`). An endpoint's secret is never among its fields. */
export type WebhookEventType =
  | "candidate.status_changed"
  | "candidate.added"
  | "candidate.removed"
  | "company.stage_changed"
  | "position.created";

export type WebhookEndpointStatus = "ACTIVE" | "DISABLED";

export type WebhookDeliveryStatus = "PENDING" | "SENDING" | "DELIVERED" | "FAILED";

export interface WebhookEndpoint {
  id: string;
  url: string;
  events: WebhookEventType[];
  status: WebhookEndpointStatus;
  consecutiveFailures: number;
  createdBy: string | null;
  createdByName: string | null;
  createdAt: string;
  lastDeliveryStatus: WebhookDeliveryStatus | null;
  lastStatusCode: number | null;
  lastError: string | null;
  lastDeliveryAt: string | null;
}

/** The endpoint with its signing secret: answered once, when it is added. */
export interface WebhookEndpointWithSecret {
  endpoint: WebhookEndpoint;
  secret: string;
}

export interface NewWebhookEndpoint {
  url: string;
  events: WebhookEventType[];
}

export interface WebhookDelivery {
  id: string;
  eventId: string;
  /** One of the event types, or `webhook.test`. */
  eventType: string;
  status: WebhookDeliveryStatus;
  attempts: number;
  lastStatusCode: number | null;
  lastError: string | null;
  createdAt: string;
  deliveredAt: string | null;
}
