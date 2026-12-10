const PROVIDER_LABELS: Record<string, string> = { google: "Google", linkedin: "LinkedIn" };

/** A provider's own name; an id nobody wrote a label for reads as itself, capitalised. */
export function providerLabel(providerId: string): string {
  return PROVIDER_LABELS[providerId] ?? providerId.charAt(0).toUpperCase() + providerId.slice(1);
}
