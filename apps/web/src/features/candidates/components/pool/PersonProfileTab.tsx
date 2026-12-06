import { CollapsibleSection } from "../../../../components/ui/CollapsibleSection";
import { DetailGrid, DetailTile } from "../../../../components/ui/DetailList";
import { formatInstantDate } from "../../../../lib/format";
import type { PersonRecord } from "../../api/types";
import { useCountries } from "../../../../lib/countries";
import {
  CANDIDATE_SOURCE_STYLES,
  candidateGenderLabel,
  LOCAL_NATIONAL_UNSET,
  localNationalLabel,
} from "../../lib/candidateVocabulary";
import { compensationFoldSummary } from "../../lib/profileFolds";
import type { ProfileSection, useProfileSections } from "../../lib/useProfileSections";
import { BackgroundStaffNote } from "../CandidateFieldGroups";
import { CareerTimeline } from "../CareerTimeline";
import { CompensationSummary } from "../CompensationSummary";
import { ClampedText } from "../ProfileParts";
import { ResearchedProfileSections } from "../ResearchedProfileSections";
import { candidatesWording } from "../../wording";

/**
 * The Profile tab: the profile every position shares, read here and edited from a position's own drawer — the summary
 * open, the rest folded, as the executive drawer's, remembered per viewer in the same place.
 */
export function PersonProfileTab({
  person,
  sections,
}: {
  person: PersonRecord;
  sections: ReturnType<typeof useProfileSections>;
}) {
  const fold = (id: ProfileSection) => ({ id, open: sections.isOpen(id), onToggle: () => sections.toggle(id) });
  const { countries } = useCountries();
  const nationality = person.nationality
    ? (countries.find((country) => country.code === person.nationality)?.name ?? person.nationality)
    : null;
  const background = [person.seniority, nationality, candidateGenderLabel(person.gender),
    person.yearsExperience != null ? `${person.yearsExperience} years` : null].filter(Boolean);
  const current = person.career[0];

  return (
    <div className="flex flex-col gap-1">
      <CollapsibleSection
        {...fold("summary")}
        title="Summary"
        summary={person.summary ? truncate(person.summary, 90) : "Not written yet"}
      >
        <div className="pb-3">
          <ClampedText
            text={person.summary ?? candidatesWording.text("personProfileTab.noSummaryWrittenYet")}
            className="text-[13px]/[1.6] text-u-text2"
          />
        </div>
      </CollapsibleSection>
      <CollapsibleSection
        {...fold("experience")}
        title="Experience"
        count={person.career.length > 0 ? person.career.length : undefined}
        summary={current ? [current.title, current.company].filter(Boolean).join(" at ") : null}
      >
        <div className="pb-3">
          <CareerTimeline career={person.career} />
        </div>
      </CollapsibleSection>
      <ResearchedProfileSections details={person.research} fold={fold} />
      <CollapsibleSection
        {...fold("background")}
        title="Background"
        summary={background.length > 0 ? background.join(" · ") : "Nothing on file"}
      >
        <div className="pb-3">
          <DetailGrid>
            <DetailTile label="Seniority" value={person.seniority} />
            <DetailTile
              label="Local national"
              value={localNationalLabel(person.localNational)}
              emptyLabel={LOCAL_NATIONAL_UNSET}
            />
            <DetailTile label="Nationality" value={nationality} emptyLabel="Not recorded" />
            <DetailTile label="Gender" value={candidateGenderLabel(person.gender)} emptyLabel="Not recorded" />
            <DetailTile
              label="Experience"
              value={person.yearsExperience != null ? `${person.yearsExperience} years` : null}
            />
          </DetailGrid>
          <BackgroundStaffNote className="mt-3" />
        </div>
      </CollapsibleSection>
      <CollapsibleSection
        {...fold("compensation")}
        title="Compensation"
        summary={compensationFoldSummary(person.compensation) ?? "Nothing on file"}
      >
        <div className="pb-3">
          <CompensationSummary compensation={person.compensation} />
        </div>
      </CollapsibleSection>

      <p className="mt-3 font-mono text-[11px] text-u-text3">
        Added to the candidates {formatInstantDate(person.addedAt)} by {person.addedByName ?? "someone"} ·{" "}
        {CANDIDATE_SOURCE_STYLES[person.source]?.label ?? person.source}
      </p>
    </div>
  );
}

function truncate(text: string, max: number): string {
  return text.length > max ? `${text.slice(0, max - 1).trimEnd()}…` : text;
}
