/**
 * Words no reworded text may put on screen (`docs/glossary.md`, Never on screen). Written into the catalogue the API
 * reads, which refuses an edit carrying one.
 */
export const NEVER_ON_SCREEN: readonly { word: string; caseSensitive: boolean }[] = [
  { word: "Nylas", caseSensitive: false },
  { word: "Bright Data", caseSensitive: false },
  { word: "ContactOut", caseSensitive: false },
  { word: "Apollo", caseSensitive: false },
  { word: "Vertex", caseSensitive: false },
  { word: "Cloud Run", caseSensitive: false },
  { word: "LightMove", caseSensitive: true },
  { word: "this deployment", caseSensitive: false },
  { word: "enabled on the server", caseSensitive: false },
  { word: "triage", caseSensitive: false },
  { word: "enrichment", caseSensitive: false },
];
