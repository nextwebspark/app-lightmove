import { useState } from "react";
import type { ReportDiversity } from "../api/types";
import { ChartEmpty } from "../components/ChartEmpty";
import { GenderPyramid } from "../components/GenderPyramid";
import { KpiTile, KpiTileRow } from "../components/KpiTiles";
import { LockedBenchmarkCard } from "../components/LockedBenchmarkCard";
import { NationalityDonut } from "../components/NationalityDonut";
import { NationalityDots } from "../components/NationalityDots";
import { ReportCard } from "../components/ReportCard";
import { Figure, ReportSection } from "../components/ReportSection";
import { ReportSelect } from "../components/ReportSelect";
import {
  ALL_LEVELS_FILTER,
  feasibility,
  type Feasibility,
  genderStats,
  levelFilterOptions,
  LOCAL_REQUIREMENTS,
  localisationStats,
  nationalityStats,
  requirementOf,
} from "../lib/diversityStats";
import { countriesOf, percent } from "../lib/figures";
import { useCountUp } from "../lib/useCountUp";
import { reportsWording } from "../wording";

/**
 * Who is in the mapped pool, counted only from what the team recorded or confirmed (#1468): local-national status for
 * localisation, citizenship by country, gender by level. The server folds every group smaller than three.
 */
export function DiversitySection({ diversity }: { diversity: ReportDiversity }) {
  const [requirement, setRequirement] = useState<string>(LOCAL_REQUIREMENTS[0].label);
  const [level, setLevel] = useState(ALL_LEVELS_FILTER);
  const local = localisationStats(diversity);
  const nationality = nationalityStats(diversity);
  const gender = genderStats(diversity);
  const fit = feasibility(diversity, { requirement, level });
  const levelLabel = level === ALL_LEVELS_FILTER ? "any level" : level;
  const other = diversity.otherGroupLabel;
  const smallest = diversity.smallestGroup;
  // Nothing confirmed to check a requirement against: the card states the gap rather than measuring zero of zero.
  const nothingConfirmed = local.base === 0;
  const nothingRecorded = nationality.total === 0;
  const heldBackNote = (count: number) => (count > 0 ? ` · ${count} held back so no one is identifiable` : "");

  return (
    <ReportSection
      question={reportsWording.text("diversitySection.whatDoesTheMappedTalent")}
      findingLabel="At these settings"
      finding={
        <>
          {gender.recorded > 0 && (
            <>
              Women are <Figure>{gender.femalePct}% of the recorded pool</Figure>
              {gender.thinnest && (
                <>
                  {" "}
                  and thinnest at{" "}
                  <Figure>
                    {gender.thinnest.level} ({gender.thinnest.femalePct}%)
                  </Figure>
                </>
              )}
              .{" "}
            </>
          )}
          {nothingConfirmed ? (
            local.heldBack > 0 ? (
              <>Too few executives have local-national status confirmed to report a localisation figure yet.</>
            ) : (
              <>Nobody&apos;s local-national status is confirmed yet, so there is no localisation figure to report.</>
            )
          ) : (
            <>
              GCC nationals are <Figure>{local.gccPct}%</Figure> of the {local.base} executives with local-national
              status confirmed{local.unconfirmed > 0 ? ` — ${local.unconfirmed} not confirmed, not counted` : ""}.
            </>
          )}
          {nationality.largest && (
            <>
              {" "}
              Nationality is recorded for {nationality.total}, and{" "}
              {nationality.largestPct > 50 ? (
                <>
                  <Figure>{nationality.largest.nationality}</Figure> holds a majority at {nationality.largestPct}%
                </>
              ) : (
                <>
                  no country holds a majority — {nationality.largest.nationality} is the largest at{" "}
                  {nationality.largestPct}%
                </>
              )}
              .
            </>
          )}
        </>
      }
      lede={
        <>
          Every figure here counts only what your team <b>recorded or confirmed</b> — never inferred from a name, a photo
          or a profile. Local-national status is what a localisation quota (Emiratisation, Nitaqat) is measured against;
          nationality is citizenship. Any group smaller than {smallest} is folded into <b>{other}</b>, so no individual
          is identifiable.
        </>
      }
    >
      <KpiTileRow>
        <KpiTile
          tone="lead"
          label="Female, overall"
          value={gender.recorded === 0 ? "—" : gender.femalePct}
          unit={gender.recorded === 0 ? undefined : "%"}
          sub={
            gender.recorded === 0
              ? gender.heldBack > 0
                ? reportsWording.text("diversitySection.recordedHeldBackSoNo", { heldBack: gender.heldBack })
                : reportsWording.text("diversitySection.noGenderRecordedYet")
              : `${gender.female} of ${gender.recorded} recorded${heldBackNote(gender.heldBack)}`
          }
        />
        {gender.thinnest && (
          <KpiTile
            label={`Female — ${gender.thinnest.level}`}
            value={gender.thinnest.femalePct}
            unit="%"
            tone="alarm"
            sub={`the thinnest level · ${gender.thinnest.recorded} recorded`}
          />
        )}
        <KpiTile label="UAE nationals" value={local.uae} unit={`/${local.base}`} sub="with local-national status confirmed" />
        <KpiTile label="KSA nationals" value={local.ksa} unit={`/${local.base}`} sub="with local-national status confirmed" />
        <KpiTile
          tone="positive"
          label="GCC nationals, overall"
          value={nothingConfirmed ? "—" : local.gccPct}
          unit={nothingConfirmed ? undefined : "%"}
          sub={reportsWording.text("diversitySection.ofWithLocalNationalStatus", {
            gcc: local.gcc,
            base: local.base,
            unconfirmed: local.unconfirmed,
            heldBackNote: heldBackNote(local.heldBack),
          })}
        />
      </KpiTileRow>

      <ReportCard
        title="Localisation feasibility checker"
        caption="how many mapped executives qualify against a local-national requirement · counted only where your team confirmed it"
        action={
          nothingConfirmed ? undefined : (
            <>
              <ReportSelect
                aria-label="Local-national requirement"
                value={requirement}
                onChange={(e) => setRequirement(e.target.value)}
              >
                {LOCAL_REQUIREMENTS.map((option) => (
                  <option key={option.label} value={option.label}>
                    {option.label}
                  </option>
                ))}
              </ReportSelect>
              <ReportSelect aria-label="Seniority level" value={level} onChange={(e) => setLevel(e.target.value)}>
                {levelFilterOptions(diversity).map((l) => (
                  <option key={l} value={l}>
                    {l}
                  </option>
                ))}
              </ReportSelect>
            </>
          )
        }
        note={
          nothingConfirmed ? (
            <>
              A requirement can only be checked against local-national status your team confirmed. Confirm it on the
              executives already mapped and this answers a client&apos;s question directly.
            </>
          ) : (
            <>
              A client requiring <b>{requirementOf(requirement).phrase}</b> at {levelLabel} can realistically draw from{" "}
              <b>{fit.qualifying}</b> of the {fit.scope} executives in that scope with local-national status confirmed.
              {fit.unconfirmedInScope > 0 && (
                <>
                  {" "}
                  <b>{fit.unconfirmedInScope} not confirmed</b> — not counted until your team confirms them.
                </>
              )}
              {local.heldBack > 0 &&
                ` ${local.heldBack} more sit at levels too small to show even folded together, held back so no one is identifiable.`}
            </>
          )
        }
      >
        {nothingConfirmed ? (
          <ChartEmpty>
            {local.heldBack > 0
              ? reportsWording.text("diversitySection.tooFewExecutivesHaveLocal")
              : reportsWording.text("diversitySection.nobodyOnThisMandateHas")}
          </ChartEmpty>
        ) : (
          <FeasibilityBody fit={fit} requirement={requirement} level={level} />
        )}
      </ReportCard>

      <ReportCard
        title="Nationality mix"
        caption={
          nothingRecorded
            ? nationality.heldBack > 0
              ? reportsWording.text("diversitySection.recordedHeldBackSoNo", { heldBack: nationality.heldBack })
              : reportsWording.text("diversitySection.noNationalityRecordedOnThis")
            : `citizenship by country, n=${nationality.total} with a nationality recorded`
        }
        note={
          nothingRecorded && nationality.heldBack === 0 ? (
            <>
              Nationality is citizenship, recorded on an executive&apos;s profile, so this ring stays empty until
              somebody records one. Set it in the Background section of a profile and this fills in.
            </>
          ) : (
            <>
              Citizenship as your team recorded it, not where they live.{" "}
              {nationality.foldedCountries > 0 &&
                `${countriesOf(nationality.foldedCountries)} with fewer than ${smallest} executives each ${nationality.foldedCountries === 1 ? "is" : "are"} folded into ${other}. `}
              {nationality.heldBack > 0 &&
                `${nationality.heldBack} more ${nationality.heldBack === 1 ? "is" : "are"} held back so no one is identifiable. `}
              A localisation quota counts local-national status — the figures above — not this mix.
            </>
          )
        }
      >
        {nothingRecorded ? (
          <ChartEmpty>
            {nationality.heldBack > 0
              ? reportsWording.text("diversitySection.tooFewNationalitiesAreRecorded")
              : reportsWording.text("diversitySection.nobodyOnThisMandateHasA")}
          </ChartEmpty>
        ) : (
          <NationalityDonut rows={diversity.nationalities} total={nationality.total} largest={nationality.largest} />
        )}
      </ReportCard>

      <ReportCard
        title="Gender through the seniority pipeline"
        caption={
          gender.recorded === 0
            ? gender.heldBack > 0
              ? reportsWording.text("diversitySection.recordedHeldBackSoNo", { heldBack: gender.heldBack })
              : reportsWording.text("diversitySection.noGenderRecordedOnThis")
            : reportsWording.text("diversitySection.femaleOfRecordedAggregateOnly", {
              femalePct: gender.femalePct,
              recorded: gender.recorded,
            })
        }
        note={
          gender.recorded === 0 && gender.heldBack === 0 ? (
            <>
              Gender is recorded on an executive&apos;s profile by your team and is never guessed, so this chart stays
              empty until somebody records one. Set it in the Background section of a profile and this fills in.
            </>
          ) : (
            <>
              Bar <b>length</b> is scaled to headcount, not share, so a small level is not drawn the
              size of a big one. Every share divides by the executives <b>recorded</b> at that level
              {gender.unrecorded > 0
                ? `, not by its headcount — ${gender.unrecorded} across the map have no gender on file`
                : ""}
              . A level where any group has fewer than {smallest} recorded is folded into <b>{other}</b>
              {gender.heldBack > 0 ? `, and ${gender.heldBack} more are held back so no one is identifiable` : ""}
              .
              {gender.recordedWithoutLevel > 0 &&
                ` ${gender.recordedWithoutLevel} recorded on executives with no seniority level count toward the overall share and sit on no bar.`}
            </>
          )
        }
      >
        {gender.recorded === 0 && gender.heldBack === 0 ? (
          <ChartEmpty>{reportsWording.text("diversitySection.nobodyOnThisMandateHasAGender")}</ChartEmpty>
        ) : gender.levels.length === 0 ? (
          <ChartEmpty>{reportsWording.text("diversitySection.tooFewGendersAreRecorded")}</ChartEmpty>
        ) : (
          <GenderPyramid stats={gender} />
        )}
      </ReportCard>

      <LockedBenchmarkCard>
        <b>Cross-mandate diversity benchmark — not built.</b> Every figure
        above is this mandate's own pool, so nothing here says whether that mix is normal for the
        sector and seniority. Comparing across mandates is a later piece of work.
      </LockedBenchmarkCard>
    </ReportSection>
  );
}

/** The checker's figures and squares. Its own component so the counters only run when it is drawn. */
function FeasibilityBody({ fit, requirement, level }: { fit: Feasibility; requirement: string; level: string }) {
  const qualifying = useCountUp(fit.qualifying);
  const share = useCountUp(percent(fit.qualifying, fit.scope));
  const scopeLabel = level === ALL_LEVELS_FILTER ? "all levels" : level;

  return (
    <>
      <KpiTileRow columns={2} className="mt-3.5">
        <KpiTile
          tone="lead"
          label="Qualifying executives"
          value={Math.round(qualifying)}
          unit={`/${fit.scope}`}
          sub={`${requirement} · ${scopeLabel}`}
        />
        <KpiTile
          label="Share of this scope"
          value={Math.round(share)}
          unit="%"
          sub={`of ${level === ALL_LEVELS_FILTER
            ? reportsWording.text("diversitySection.everyoneWithLocalNationalStatus")
            : reportsWording.text("diversitySection.executivesWithItConfirmed", {
              level,
            })}`}
        />
      </KpiTileRow>
      {fit.byLevel.length === 0 ? (
        <ChartEmpty>{reportsWording.text("diversitySection.noExecutiveWithLocalNational")}</ChartEmpty>
      ) : (
        <>
          <div className="mb-3 mt-5 text-xs text-u-text3">
            {reportsWording.text("diversitySection.whereTheySitByLevel", {
              requirement: requirement,
            })}
          </div>
          <NationalityDots feasibility={fit} />
        </>
      )}
    </>
  );
}
