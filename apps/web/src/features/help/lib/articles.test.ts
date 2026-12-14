import { describe, expect, it } from "vitest";
import { articlesForPage, HELP_ARTICLES, searchArticles } from "./articles";

describe("help articles", () => {
  it("finds every article's text in docs/help", () => {
    for (const article of HELP_ARTICLES) {
      if (article.href) continue;
      expect(article.body, article.slug).toBeTruthy();
    }
  });

  it("never names a vendor, the deployment or the internal word triage", () => {
    for (const article of HELP_ARTICLES) {
      expect(`${article.title} ${article.summary} ${article.body ?? ""}`).not.toMatch(
        /\bNylas\b|\bthis deployment\b|\btriage\b|\bApollo\b|\bBright Data\b|\bContactOut\b/i,
      );
    }
  });

  it("offers the page's own help first", () => {
    expect(articlesForPage("/projects/p1/strategy").map((article) => article.slug)).toContain("filter-the-market");
    expect(articlesForPage("/projects/p1/companies/universe").map((article) => article.slug)).toContain(
      "find-executives",
    );
    expect(articlesForPage("/projects/p1/outreach").map((article) => article.slug)).toEqual([
      "outreach-conversations",
      "outreach-mailbox",
    ]);
    expect(articlesForPage("/settings/webhooks").map((article) => article.slug)).toEqual(["automations"]);
    expect(articlesForPage("/team")).toEqual([]);
  });

  it("leaves out the Shortlisted and Declined article while those stages are off", () => {
    expect(HELP_ARTICLES.map((article) => article.slug)).not.toContain("companies-pages");
  });

  it("searches titles, summaries and text, every word", () => {
    expect(searchArticles("spreadsheet")[0].slug).toBe("import-spreadsheet");
    expect(searchArticles("reply stops")).toEqual(
      expect.arrayContaining([expect.objectContaining({ slug: "outreach-mailbox" })]),
    );
    expect(searchArticles("   ")).toEqual([]);
  });
});
