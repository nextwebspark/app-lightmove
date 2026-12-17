import ts from "typescript";
import { describe, expect, it } from "vitest";
import baseline from "./wordingRatchet.baseline.json";

/**
 * Long English written straight into a screen cannot be reworded from Platform → Wording (`docs/platform-wording.md`):
 * it belongs in a wording module. No screen may gain such a sentence; counts only go down. Rewrite the baseline with
 *   UPDATE_WORDING_BASELINE=1 npx vitest run src/lib/wordingRatchet.test.ts
 */
// Hooks and helpers too: a toast is as often raised in a .ts file. Wording modules are where the text belongs.
const sources = import.meta.glob<string>(
  ["../**/*.{ts,tsx}", "!../**/*.test.{ts,tsx}", "!../components/ui/**", "!../test/**", "!../**/wording.ts", "!./errorCodes.ts", "!./wording/**"],
  { query: "?raw", import: "default", eager: true },
);

/** Four words or more, or a whole sentence; a string must also start as prose does, so class lists are not counted. */
function isSentence(text: string, fromJsx: boolean): boolean {
  const words = text.split(/\s+/).filter(Boolean);
  const reads = words.length >= 4 || (words.length >= 2 && /[.?!]$/.test(text));
  return reads && (fromJsx || /^[A-Z"“'(]/.test(text));
}

/** A class list built from parts (`${base} px-2 text-sm`): most of its words carry a dash, a colon or a bracket. */
function looksLikeClassList(text: string): boolean {
  const words = text.split(" ");
  return words.filter((word) => /[-:[\]/]/.test(word)).length * 2 > words.length;
}

/** Out of scope by decision (`docs/platform-wording.md`): a field's label, its placeholder, a title, a class list. */
const NOT_PROSE_ATTRIBUTES = new Set(["className", "placeholder", "label", "aria-label", "title", "alt", "id", "name", "type", "role"]);

function inAttributeOutOfScope(node: ts.Node): boolean {
  for (let parent = node.parent; parent && !ts.isJsxElement(parent) && !ts.isSourceFile(parent); parent = parent.parent) {
    if (ts.isJsxAttribute(parent)) return NOT_PROSE_ATTRIBUTES.has(parent.name.getText());
  }
  return false;
}

function sentencesIn(path: string, source: string): number {
  const file = ts.createSourceFile(path, source, ts.ScriptTarget.Latest, true, path.endsWith(".tsx") ? ts.ScriptKind.TSX : ts.ScriptKind.TS);
  let count = 0;
  const visit = (node: ts.Node) => {
    if (ts.isImportDeclaration(node) || ts.isExportDeclaration(node)) return;
    if (ts.isJsxText(node)) {
      const text = node.text.replace(/\s+/g, " ").trim();
      if (text && isSentence(text, true)) count += 1;
    } else if (ts.isStringLiteral(node) || ts.isNoSubstitutionTemplateLiteral(node)) {
      const text = node.text.replace(/\s+/g, " ").trim();
      if (isSentence(text, false) && !inAttributeOutOfScope(node)) count += 1;
    } else if (ts.isTemplateExpression(node)) {
      // The whole template, each value a capitalised word, so one opening with `${name}` still reads as a sentence.
      const literals = [node.head.text, ...node.templateSpans.map((span) => span.literal.text)];
      const text = literals.join("Value ").replace(/\s+/g, " ").trim();
      const ownWords = literals.join(" ").split(/\s+/).filter((word) => /^[A-Za-z'’]{2,}/.test(word)).length;
      const opening = node.head.text.replace(/\s+/g, " ").trim();
      const whole = ownWords >= 3 && isSentence(text, false) && !looksLikeClassList(text);
      if ((isSentence(opening, false) || whole) && !inAttributeOutOfScope(node)) count += 1;
    }
    ts.forEachChild(node, visit);
  };
  visit(file);
  return count;
}

const current: Record<string, number> = Object.fromEntries(
  Object.entries(sources)
    .map(([path, source]) => [path.replace(/^\.\.\//, ""), sentencesIn(path, source)] as const)
    .filter(([, count]) => count > 0)
    .sort(([a], [b]) => a.localeCompare(b)),
);

const updating = Boolean(import.meta.env.UPDATE_WORDING_BASELINE);

if (updating) {
  const fs = (await import(/* @vite-ignore */ `node:${"fs"}`)) as { writeFileSync: (path: string, data: string) => void };
  fs.writeFileSync("src/lib/wordingRatchet.baseline.json", `${JSON.stringify(current, null, 2)}\n`);
}

describe("wording ratchet", () => {
  const allowed = updating ? current : (baseline as Record<string, number>);

  it("lets no screen gain long English that cannot be reworded", () => {
    const grown = Object.entries(current)
      .filter(([path, count]) => count > (allowed[path] ?? 0))
      .map(([path, count]) => `${path}: ${allowed[path] ?? 0} → ${count} (move it into a wording module)`);
    expect(grown).toEqual([]);
  });

  it("holds the baseline to what the screens still have, so a move cannot be spent again", () => {
    const slack = Object.entries(allowed)
      .filter(([path, count]) => (current[path] ?? 0) < count)
      .map(([path, count]) => `${path}: ${count} → ${current[path] ?? 0}`);
    expect(slack, "rerun with UPDATE_WORDING_BASELINE=1 to lower the baseline").toEqual([]);
  });

  it("reads the screens", () => {
    expect(Object.keys(sources).length).toBeGreaterThan(100);
  });
});
