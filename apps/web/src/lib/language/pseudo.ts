import { parse, TYPE, type MessageFormatElement } from "@formatjs/icu-messageformat-parser";
import { printAST } from "@formatjs/icu-messageformat-parser/printer.js";

const ACCENTED: Readonly<Record<string, string>> = {
  a: "á", e: "é", i: "í", o: "ö", u: "ü", c: "ç", n: "ñ", s: "š", y: "ý", z: "ž",
  A: "Å", E: "É", I: "Í", O: "Ö", U: "Ü", C: "Ç", N: "Ñ", S: "Š", Y: "Ý", Z: "Ž",
};

/** German runs up to a third longer than English; the padding stands in for it. */
const EXPANSION = 0.35;

const pseudoTexts = new Map<string, string>();

/** The text accented and a third longer, between ⟦ ⟧, its arguments, choices and tags kept as they are. */
export function pseudoOf(text: string): string {
  let pseudo = pseudoTexts.get(text);
  if (pseudo === undefined) {
    pseudo = `⟦${accentedMessage(text)}${"·".repeat(Math.ceil(text.length * EXPANSION))}⟧`;
    pseudoTexts.set(text, pseudo);
  }
  return pseudo;
}

const PLAIN_PART = /(\{[A-Za-z][A-Za-z0-9]*\}|<\/?[A-Za-z][^>]*>)/;
const CHOICE = /\{\s*[A-Za-z][A-Za-z0-9]*\s*,/;

function accentedMessage(text: string): string {
  // A plain text keeps its placeholders, tags and apostrophes exactly; only a text with a choice is rewritten as ICU.
  if (!CHOICE.test(text)) {
    return text
      .split(PLAIN_PART)
      .map((part) => (PLAIN_PART.test(part) ? part : accented(part)))
      .join("");
  }
  for (const ignoreTag of [false, true]) {
    try {
      return printAST(accentedElements(parse(text, { ignoreTag })));
    } catch {
      // Not a message read this way: try the next, then the plain text.
    }
  }
  return accented(text);
}

function accentedElements(elements: MessageFormatElement[]): MessageFormatElement[] {
  return elements.map((element) => {
    if (element.type === TYPE.literal) return { ...element, value: accented(element.value) };
    if (element.type === TYPE.tag) return { ...element, children: accentedElements(element.children) };
    if (element.type === TYPE.plural || element.type === TYPE.select) {
      const options = Object.fromEntries(
        Object.entries(element.options).map(([choice, option]) => [
          choice,
          { ...option, value: accentedElements(option.value) },
        ]),
      );
      return { ...element, options };
    }
    return element;
  });
}

function accented(text: string): string {
  return [...text].map((character) => ACCENTED[character] ?? character).join("");
}
