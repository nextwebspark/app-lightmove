import { request } from "../../../lib/apiClient";
import type { NewWebhookEndpoint, WebhookDelivery, WebhookEndpoint, WebhookEndpointWithSecret } from "./types";

/** Settings → Webhooks: the admin's alone, and only in a session. */

export const WEBHOOKS_KEY = ["workspace", "webhooks"] as const;

export const deliveriesKey = (endpointId: string) => [...WEBHOOKS_KEY, endpointId, "deliveries"] as const;

export function webhooks(signal?: AbortSignal): Promise<WebhookEndpoint[]> {
  return request<WebhookEndpoint[]>("/workspace/webhooks", { signal });
}

export function addWebhook(payload: NewWebhookEndpoint): Promise<WebhookEndpointWithSecret> {
  return request<WebhookEndpointWithSecret>("/workspace/webhooks", { method: "POST", body: payload });
}

export function turnOn(endpointId: string): Promise<WebhookEndpoint> {
  return request<WebhookEndpoint>(`/workspace/webhooks/${endpointId}`, { method: "PATCH", body: { enabled: true } });
}

export function deleteWebhook(endpointId: string): Promise<void> {
  return request<void>(`/workspace/webhooks/${endpointId}`, { method: "DELETE" });
}

export function sendTest(endpointId: string): Promise<void> {
  return request<void>(`/workspace/webhooks/${endpointId}/test`, { method: "POST" });
}

export function deliveries(endpointId: string, signal?: AbortSignal): Promise<WebhookDelivery[]> {
  return request<WebhookDelivery[]>(`/workspace/webhooks/${endpointId}/deliveries`, { signal });
}

export function sendAgain(endpointId: string, deliveryId: string): Promise<void> {
  return request<void>(`/workspace/webhooks/${endpointId}/deliveries/${deliveryId}/redeliver`, { method: "POST" });
}
