import { describe, expect, it } from "vitest";
import { anUploadedReport } from "../test/reportFixtures";
import { entryPartsOf, rolesBefore, rolesOf, roleTagsOf } from "./writtenParts";

describe("writtenParts", () => {
  it("reads an employer's roles as the server does: a title and dates, its remit, its achievements", () => {
    expect(
      rolesOf("Group Finance Director · 2019 – Present\nRuns treasury\n- Cut costs\nController\nAudit lead\n· 2005"),
    ).toEqual([
      { title: "Group Finance Director", dates: "2019 – Present" },
      { title: "Controller", dates: "" },
      { title: "", dates: "2005" },
    ]);
  });

  it("matches a role to the one before it by title and dates first, then by title, and a new one to none", () => {
    const before = [
      { title: "Director", dates: "2019 – Present" },
      { title: "Director", dates: "2015 – 2019" },
    ];
    const now = [
      { title: "CFO", dates: "2025" },
      { title: "director", dates: "2015 – 2019" },
      { title: "Director", dates: "2019 – 2025" },
    ];

    expect(rolesBefore(before, now)).toEqual([null, 1, 0]);
  });

  it("passes over an empty bullet and a non-breaking space as the server does", () => {
    expect(rolesOf("CEO · 2020\n-\nRan sales")).toEqual([{ title: "CEO", dates: "2020" }]);
    expect(rolesOf("CEO\u00a0·\u00a02019")).toEqual([{ title: "CEO\u00a0·\u00a02019", dates: "" }]);
  });

  it("keeps a typed part's role through a fix to that role's own line, and two alike roles apart", () => {
    const entry = anUploadedReport().draft!.career[0];
    const tags = roleTagsOf([entry]);
    const keys = (text: string) => entryPartsOf(entry, text, tags).map((part) => part.key);

    expect(keys("Group Finance Director · 2019 – Present\nFinance Director · 2014 – 2019")).toEqual(
      keys(entry.text),
    );
    expect(new Set(keys("Consultant\n- X\nConsultant\n- Y")).size).toBe(3);
  });

  it("gives a role written in an empty part of each kind its roles take", () => {
    const career = anUploadedReport().draft!.career;
    const parts = entryPartsOf(career[0], `Adviser · 2026\n${career[0].text}`, roleTagsOf(career));

    expect(parts.map((part) => [part.roleTitle, part.value])).toEqual([
      [null, "A Gulf holding group"],
      ["Adviser", null],
      ["Group Finance Director", "Still there"],
      ["Finance Director", "Promoted"],
    ]);
  });
});
