import { afterEach, describe, expect, it } from "vitest";
import { setWorkspaceMode, showTranslations } from "../language/languageStore";
import { ENGLISH, languageOf, PSEUDO } from "../language/languages";
import { defineWording, placeholdersOf } from "./wording";

const GERMAN = languageOf("de")!;
const POLISH = languageOf("pl")!;

const texts = defineWording(
  "wordingLanguageTest",
  { page: "Test" },
  {
    archived: { kind: "toast", text: "{name} archived after {count} days." },
    shortlisted: {
      kind: "toast",
      text: "{count, plural, one {# executive is} other {# executives are}} on {name}'s shortlist.",
    },
    askUnit: { kind: "help", text: "Ask the {unitLower} first." },
    bold: { kind: "description", text: "Reach <b>{name}</b> today." },
    quoted: { kind: "description", text: "Don't delete '<b>{name}</b>' now." },
  },
);

afterEach(() => {
  showTranslations(ENGLISH, {});
  setWorkspaceMode(null);
});

describe("a text in the reader's language", () => {
  it("fills a plain text exactly as before: a number ungrouped, a missing value left as written", () => {
    expect(texts.text("archived", { name: "Mira", count: 12345 })).toBe("Mira archived after 12345 days.");
    expect(texts.text("archived", { count: 3 })).toBe("{name} archived after 3 days.");
  });

  it("chooses a plural's words by the language's own rules", () => {
    expect(texts.text("shortlisted", { count: 1, name: "Mira" })).toBe("1 executive is on Mira's shortlist.");
    expect(texts.text("shortlisted", { count: 3, name: "Mira" })).toBe("3 executives are on Mira's shortlist.");

    showTranslations(POLISH, {
      "wordingLanguageTest.shortlisted": {
        text: "{count, plural, one {# kandydat jest} few {# kandydaci są} many {# kandydatów jest} other {# kandydata jest}} na liście {name}.",
        from: "000000000000",
      },
    });
    expect(texts.text("shortlisted", { count: 3, name: "Mira" })).toBe("3 kandydaci są na liście Mira.");
    expect(texts.text("shortlisted", { count: 5, name: "Mira" })).toBe("5 kandydatów jest na liście Mira.");
  });

  it("serves a translation, choosing a noun by the workspace's mode, and the English where none fits", () => {
    showTranslations(GERMAN, {
      "wordingLanguageTest.askUnit": {
        text: "Fragen Sie zuerst {mode, select, agency {den Mandanten} other {den Geschäftsbereich}}.",
        from: "000000000000",
      },
      "wordingLanguageTest.archived": { text: "{firstName} nach {count} Tagen archiviert.", from: "000000000000" },
    });

    setWorkspaceMode("AGENCY");
    expect(texts.text("askUnit", { unitLower: "client" })).toBe("Fragen Sie zuerst den Mandanten.");
    setWorkspaceMode("COMPANY");
    expect(texts.text("askUnit", { unitLower: "business unit" })).toBe("Fragen Sie zuerst den Geschäftsbereich.");
    expect(texts.text("archived", { name: "Mira", count: 2 })).toBe("Mira archived after 2 days.");
    expect(texts.text("shortlisted", { count: 2, name: "Mira" })).toBe("2 executives are on Mira's shortlist.");
  });

  it("gives way to the English when a translation's values do not fit it", () => {
    showTranslations(GERMAN, {
      "wordingLanguageTest.archived": {
        text: "{name, plural, one {Eins} other {Viele}} nach {count} Tagen archiviert.",
        from: "000000000000",
      },
    });

    expect(texts.text("archived", { name: "Mira", count: 2 })).toBe("Mira archived after 2 days.");
  });

  it("never serves a translation whose straight apostrophe would quote a placeholder away", () => {
    showTranslations(languageOf("fr")!, {
      "wordingLanguageTest.shortlisted": {
        text: "{count, plural, one {# cadre} other {# cadres}} sur la liste de l'{name}.",
        from: "000000000000",
      },
    });
    expect(texts.text("shortlisted", { count: 2, name: "Mira" })).toBe("2 executives are on Mira's shortlist.");

    showTranslations(languageOf("fr")!, {
      "wordingLanguageTest.shortlisted": {
        text: "{count, plural, one {# cadre} other {# cadres}} sur la liste de l’{name}.",
        from: "000000000000",
      },
    });
    expect(texts.text("shortlisted", { count: 2, name: "Atelier" })).toBe("2 cadres sur la liste de l’Atelier.");
  });

  it("draws a text's markup through the tags it is given", () => {
    const drawn = texts.rich("bold", { name: "Mira" }, { b: (chunks) => `[${chunks.join("")}]` });

    expect(drawn.join("")).toBe("Reach [Mira] today.");
  });

  it("keeps a plain text's apostrophes as its own words when it draws markup", () => {
    const drawn = texts.rich("quoted", { name: "Mira" }, { b: (chunks) => `[${chunks.join("")}]` });

    expect(drawn.join("")).toBe("Don't delete '[Mira]' now.");
  });

  it("shows the pseudo language accented and longer, its arguments kept", () => {
    showTranslations(PSEUDO, {});

    const pseudo = texts.text("shortlisted", { count: 2, name: "Mira" });
    expect(pseudo).toMatch(/^⟦2 éxéçütívéš áré öñ Mira'š šhörtlíšt\.·+⟧$/);
  });

  it("names a message's arguments, those inside its choices included, and a plain text's by its braces", () => {
    expect(placeholdersOf("{mode, select, agency {Ask {contact}} other {Ask {unit}}}")).toEqual(["contact", "mode", "unit"]);
    expect(placeholdersOf("{count, plural, one {item} other {items}} for {name}")).toEqual(["count", "name"]);
    expect(placeholdersOf("'{name}' and {other}")).toEqual(["name", "other"]);
  });
});
