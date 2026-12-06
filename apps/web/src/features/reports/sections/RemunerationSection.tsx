import { useQueryClient } from "@tanstack/react-query";
import { useCallback, useState } from "react";
import { SegmentedControl } from "../../../components/ui/SegmentedControl";
import { CandidateDrawerById } from "../../candidates/components/CandidateDrawerById";
import type { Project } from "../../projects/api/types";
import * as reportApi from "../api/reportApi";
import type { ReportRemuneration } from "../api/types";
import { ChartEmpty } from "../components/ChartEmpty";
import { CompensationStrip } from "../components/CompensationStrip";
import { KpiTile, KpiTileRow } from "../components/KpiTiles";
import { Legend } from "../components/Legend";
import { LockedBenchmarkCard } from "../components/LockedBenchmarkCard";
import { ReportCard } from "../components/ReportCard";
import { Figure, ReportSection } from "../components/ReportSection";
import { ReportSelect } from "../components/ReportSelect";
import {
  ALL_COUNTRIES,
  type CompensationMeasure,
  compensationStats,
  countriesOf,
  localNationalGap,
} from "../lib/compensationStats";
import { formatCompactMoney, ordinal, percent } from "../lib/figures";
import { STATUS_TONES } from "../lib/statusTone";
import { reportsWording } from "../wording";

const MEASURE_OPTIONS = [
  { value: "package" as const, label: "Total package" },
  { value: "fixed" as const, label: "Total fixed" },
];

const STATUS_LEGEND = Object.values(STATUS_TONES).map((tone) => ({
  label: tone.label,
  swatchClass: tone.swatch,
  shape: "dot" as const,
}));

/** Are we underpaying, against what the market has actually disclosed rather than an estimate? */
export function RemunerationSection({ project, remuneration }: { project: Project; remuneration: ReportRemuneration }) {
  const [measure, setMeasure] = useState<CompensationMeasure>("package");
  const [country, setCountry] = useState(ALL_COUNTRIES);
  const [selectedCandidateId, setSelectedCandidateId] = useState<string | null>(null);
  const closeCandidate = useCallback(() => setSelectedCandidateId(null), []);
  const queryClient = useQueryClient();
  const stats = compensationStats(remuneration, { measure, country });
  const gap = localNationalGap(remuneration);
  // Staff only: the server sends a client seat no comparison, and the card is not drawn.
  const pay = remuneration.localNationalPay;
  const currency = remuneration.currency;
  const money = (amount: number) => formatCompactMoney(currency, amount);
  const measureLabel = measure === "package" ? "total package" : "fixed pay";
  const scopeParts = country !== ALL_COUNTRIES ? [`in ${country}`] : [];
  const scope = scopeParts.length ? ` (${scopeParts.join(", ")})` : "";
  const total = stats.disclosures.length;
  const hasBand = stats.band !== null;

  return (
    <ReportSection
      question={reportsWording.text("remunerationSection.areWeUnderpayingAgainstReal")}
      findingLabel="At these settings"
      finding={
        stats.band === null ? (
          <>
            The brief states <Figure>no salary band</Figure> yet, so {remuneration.disclosures.length} disclosed packages are
            shown without a benchmark to rank against.
          </>
        ) : stats.isReliable && stats.ceilingPercentile !== null ? (
          <>
            Our offered ceiling (<Figure>{money(stats.band.high)} {measureLabel}</Figure>) sits at the{" "}
            <Figure>{ordinal(stats.ceilingPercentile)} percentile</Figure> of {total} disclosed packages{scope} —{" "}
            {stats.aboveBand} of {total} are priced above it
            {stats.notInterested > 0 ? `, and so were ${stats.notInterestedAboveBand} of ${stats.notInterested} who said no` : ""}.
          </>
        ) : (
          <>
            Only <Figure>{total} disclosed package{total === 1 ? "" : "s"}</Figure>
            {scope} — too few to compute a reliable percentile.
          </>
        )
      }
      lede={
        <>
          Every point below is a <b>named executive</b> whose package is on file — evidence from this mandate's own
          conversations, not a market survey. Click one for the full picture.
        </>
      }
    >
      <KpiTileRow>
        <KpiTile
          tone="lead"
          label="Disclosed packages"
          value={total}
          sub={scope ? scope.replace(/[()]/g, "") : `in ${currency}${remuneration.otherCurrency > 0 ? ` · ${remuneration.otherCurrency} in other currencies not shown` : ""}`}
        />
        <KpiTile label="Median disclosed" value={total ? money(stats.median) : "—"} sub={`${measureLabel} / yr`} />
        <KpiTile
          tone="alarm"
          label="Percentile of our ceiling"
          value={stats.ceilingPercentile === null ? "—" : ordinal(stats.ceilingPercentile)}
          sub={
            !hasBand
              ? "no band in the brief"
              : stats.ceilingPercentile === null
                ? "n too small to compute"
                : stats.ceilingPercentile < 50
                  ? "most of the market pays more"
                  : "competitive against this pool"
          }
        />
        <KpiTile
          tone="alarm"
          label="Priced above our band"
          value={hasBand ? stats.aboveBand : "—"}
          unit={hasBand ? `/${total}` : undefined}
          sub={hasBand ? reportsWording.text("remunerationSection.ofDisclosedPackages", {
            percent: percent(stats.aboveBand, total),
          }) : reportsWording.text("remunerationSection.noBandInTheBrief")}
        />
      </KpiTileRow>

      <ReportCard
        title="Disclosed compensation"
        caption={`n = ${total} named executives${scope} · click a dot for detail`}
        action={
          <>
            <SegmentedControl variant="uncava" label="Compensation measure" options={MEASURE_OPTIONS} value={measure} onChange={setMeasure} />
            <ReportSelect aria-label="Country" value={country} onChange={(e) => setCountry(e.target.value)}>
              {countriesOf(remuneration).map((c) => (
                <option key={c} value={c}>
                  {c}
                </option>
              ))}
            </ReportSelect>
          </>
        }
        note={
          total === 0
            ? reportsWording.text("remunerationSection.tryAllCountriesForA")
            : !hasBand
              ? reportsWording.text("remunerationSection.stateTheCompensationBandIn")
              : stats.notInterested > 0
                ? reportsWording.text("remunerationSection.ofWhoSaidNoWere", {
                  notInterestedAboveBand: stats.notInterestedAboveBand,
                  notInterested: stats.notInterested,
                  scope,
                })
                : reportsWording.text("remunerationSection.nobodyInThisSliceHas", { scope })
        }
      >
        <Legend
          className="mb-1 mt-3"
          items={[...STATUS_LEGEND, { label: "Median", swatchClass: "bg-u-offlimits", shape: "dashed" }]}
        />
        {total > 0 ? (
          <CompensationStrip stats={stats} currency={currency} onSelect={(disclosure) => setSelectedCandidateId(disclosure.id)} />
        ) : (
          <ChartEmpty>{reportsWording.text("remunerationSection.noDisclosedPackagesInThis")}</ChartEmpty>
        )}
      </ReportCard>

      {pay && (
        <ReportCard
          title="Pay by local-national status"
          caption={`total package · all ${remuneration.disclosures.length} disclosures · a fixed comparison, independent of the filters above`}
          note={
            gap ? (
              <>
                {gap.higherSide === "notLocal" ? (
                  <>
                    In this pool, <b>executives who are not local nationals command a {gap.gapPct}% premium</b> over GCC
                    nationals. Worth confirming at scale before pricing a localisation requirement.
                  </>
                ) : (
                  <>
                    <b>GCC nationals command a {gap.gapPct}% premium</b> over executives who are not local nationals in
                    this pool — worth pricing in explicitly if this mandate needs a GCC national.
                  </>
                )}{" "}
                Counted only where your team confirmed local-national status; both sides clear n ≥{" "}
                {pay.reliableFrom}.
              </>
            ) : (
              reportsWording.text("remunerationSection.tooFewDisclosuresPerLocal")
            )
          }
        >
          {gap && (
            <KpiTileRow columns={2}>
              <KpiTile
                tone="lead"
                label="GCC nationals, median"
                value={money(gap.gccMedian)}
                sub={`n = ${gap.gccCount} disclosures`}
              />
              <KpiTile
                label="Not local nationals, median"
                value={money(gap.notLocalMedian)}
                sub={`n = ${gap.notLocalCount} disclosures`}
              />
            </KpiTileRow>
          )}
        </ReportCard>
      )}

      <LockedBenchmarkCard>
        <b>Cross-mandate compensation benchmark — not built.</b> The percentile
        above ranks our band against the executives <i>this</i> mandate has spoken to, not against the
        market. Aggregating verified packages across mandates is a later piece of work.
      </LockedBenchmarkCard>

      <CandidateDrawerById
        project={project}
        candidateId={selectedCandidateId}
        onClose={closeCandidate}
        onChanged={() => void queryClient.invalidateQueries({ queryKey: reportApi.REPORT_KEY(project.id) })}
      />
    </ReportSection>
  );
}
