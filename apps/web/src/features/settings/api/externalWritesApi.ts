import { request } from "../../../lib/apiClient";

/** The admin's say over changes from outside Uncava: through API keys, and through AI apps over MCP. Off until turned on. */
export interface ExternalWrites {
  publicApi: boolean;
  mcp: boolean;
}

export const EXTERNAL_WRITES_KEY = ["workspace", "external-writes"] as const;

export function externalWrites(signal?: AbortSignal): Promise<ExternalWrites> {
  return request<ExternalWrites>("/workspace/external-writes", { signal });
}

export function changeExternalWrites(payload: ExternalWrites): Promise<ExternalWrites> {
  return request<ExternalWrites>("/workspace/external-writes", { method: "PUT", body: payload });
}
