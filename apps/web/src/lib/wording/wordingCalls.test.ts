import ts from "typescript";
import { describe, expect, it } from "vitest";
import { cataloguedTexts } from "./wording";

// Every call passes exactly the placeholders its text names: a missing value would show "{name}" to a reader.
// A call whose key or values are not written out in place (a variable, a spread), and useWording, are not checked.
import.meta.glob(["../../**/wording.ts", "../errorCodes.ts"], { eager: true });
const modules = import.meta.glob<string>("../../**/wording.ts", { query: "?raw", import: "default", eager: true });
const sources = import.meta.glob<string>(["../../**/*.{ts,tsx}", "!../../**/*.test.{ts,tsx}", "!../../**/wording.ts"], {
  query: "?raw",
  import: "default",
  eager: true,
});

const namespaceOf = new Map<string, string>();
for (const source of Object.values(modules)) {
  for (const match of source.matchAll(/export const (\w+) = defineWording\(\s*"([^"]+)"/g)) namespaceOf.set(match[1], match[2]);
}
let checked = 0;
const placeholdersOf = new Map(cataloguedTexts().map((text) => [text.key, [...text.placeholders].sort()]));

function valuesPassed(call: ts.CallExpression): string[] | null {
  const values = call.arguments[1];
  if (!values) return [];
  if (!ts.isObjectLiteralExpression(values)) return null;
  const names: string[] = [];
  for (const property of values.properties) {
    if (ts.isShorthandPropertyAssignment(property) || ts.isPropertyAssignment(property)) names.push(property.name.getText());
    else return null;
  }
  return names.sort();
}

function mismatchesIn(path: string, source: string): string[] {
  const file = ts.createSourceFile(path, source, ts.ScriptTarget.Latest, true, path.endsWith(".tsx") ? ts.ScriptKind.TSX : ts.ScriptKind.TS);
  const found: string[] = [];
  const visit = (node: ts.Node) => {
    if (
      ts.isCallExpression(node) &&
      ts.isPropertyAccessExpression(node.expression) &&
      node.expression.name.text === "text" &&
      ts.isIdentifier(node.expression.expression) &&
      namespaceOf.has(node.expression.expression.text) &&
      node.arguments[0] &&
      ts.isStringLiteral(node.arguments[0])
    ) {
      const key = `${namespaceOf.get(node.expression.expression.text)}.${node.arguments[0].text}`;
      const expected = placeholdersOf.get(key);
      const passed = valuesPassed(node);
      if (passed) checked += 1;
      if (!expected) found.push(`${path}: ${key} is not a wording text`);
      else if (passed && passed.join(",") !== expected.join(",")) {
        found.push(`${path}: ${key} names {${expected.join("}, {")}} but is passed ${passed.join(", ") || "nothing"}`);
      }
    }
    ts.forEachChild(node, visit);
  };
  visit(file);
  return found;
}

describe("wording calls", () => {
  it("pass every text exactly the placeholders it names", () => {
    expect(namespaceOf.size).toBeGreaterThan(20);
    const mismatches = Object.entries(sources).flatMap(([path, source]) => mismatchesIn(path.replace(/^\.\.\/\.\.\//, ""), source));
    expect(mismatches).toEqual([]);
    expect(checked).toBeGreaterThan(1500);
  });
});
