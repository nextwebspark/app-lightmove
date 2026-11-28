/**
 * The accent colour Standard draws its headings, rules and rating bars in. Six hex digits, with or without the `#`,
 * and dark enough against white paper to read in print: WCAG's 4.5 : 1, the contrast normal-size text needs.
 */

export const MIN_PRINT_CONTRAST = 4.5;

/** The mockup's swatches, the neutral dark (Standard's own default) among them. */
export const ACCENT_SWATCHES: readonly { hex: string; name: string }[] = [
  { hex: "#0F5C63", name: "Teal" },
  { hex: "#1F2A44", name: "Navy" },
  { hex: "#7A1F2B", name: "Burgundy" },
  { hex: "#1F2A37", name: "Neutral dark, the default" },
  { hex: "#D9A93F", name: "Gold" },
];

const HEX = /^#?[0-9a-fA-F]{6}$/;

export function isAccentColour(value: string): boolean {
  return HEX.test(value.trim());
}

/** `0f5c63` or ` #0F5C63 ` as `#0F5C63`; null for anything that is not six hex digits. */
export function normalisedAccent(value: string): string | null {
  const trimmed = value.trim();
  if (!HEX.test(trimmed)) return null;
  return `#${trimmed.replace("#", "").toUpperCase()}`;
}

/** The colour's contrast against white, as WCAG 2 measures it: 21 for black, 1 for white. */
export function contrastOnWhite(hex: string): number {
  const digits = hex.replace("#", "");
  const [red, green, blue] = [0, 2, 4]
    .map((start) => parseInt(digits.slice(start, start + 2), 16) / 255)
    .map((channel) => (channel <= 0.03928 ? channel / 12.92 : ((channel + 0.055) / 1.055) ** 2.4));
  const luminance = 0.2126 * red + 0.7152 * green + 0.0722 * blue;
  return 1.05 / (luminance + 0.05);
}
