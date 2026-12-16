import { render, screen } from "@testing-library/react";
import { MemoryRouter } from "react-router-dom";
import { describe, expect, it } from "vitest";
import { SAMPLE_REPORT } from "../../../test/sampleReport";
import type { TalentHub } from "../api/types";
import { HubDrawer } from "./HubDrawer";

function renderHub(hub: TalentHub) {
  render(
    <MemoryRouter>
      <HubDrawer hub={hub} located={116} currency="AED" highestMedian={1_150_000} projectId="p1" onClose={() => {}} />
    </MemoryRouter>,
  );
}

/** A hub's background shares are the server's to hold back; the drawer draws a dash, never a guess. */
describe("HubDrawer", () => {
  const uae = SAMPLE_REPORT.market.hubs[0];

  it("draws a hub's female and GCC shares over the denominators the server states", () => {
    renderHub(uae);

    expect(screen.getByText("28%")).toBeInTheDocument();
    expect(screen.getByText("GCC nationals · 52 confirmed")).toBeInTheDocument();
    expect(screen.getByText("13%")).toBeInTheDocument();
  });

  it("draws a dash where the server held a share back so no one is identifiable", () => {
    renderHub({ ...uae, female: null, recordedGender: null, gccNationals: null, localNationalConfirmed: null });

    expect(screen.getAllByText("—")).toHaveLength(2);
    expect(screen.getByText("GCC nationals · held back so no one is identifiable")).toBeInTheDocument();
  });
});
