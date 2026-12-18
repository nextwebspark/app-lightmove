import { describe, expect, it } from "vitest";
import serverSource from "../../../../../api/src/main/java/app/lightmove/api/core/email/constant/AiDisclosure.java?raw";
import { AI_DISCLOSURE } from "./aiDisclosure";

describe("AI_DISCLOSURE", () => {
  it("is word for word the sentence every privacy email sends", () => {
    const joined = serverSource.replace(/"\s*\+\s*"/g, "");
    expect(joined).toContain(`"${AI_DISCLOSURE}"`);
  });
});
