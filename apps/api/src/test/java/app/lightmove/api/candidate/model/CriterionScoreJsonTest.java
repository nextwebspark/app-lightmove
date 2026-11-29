package app.lightmove.api.candidate.model;

import static org.assertj.core.api.Assertions.assertThat;

import app.lightmove.api.candidate.constant.EvidenceSourceKind;
import app.lightmove.api.candidate.constant.ScorecardReportSection;
import app.lightmove.api.common.constant.CompetencyPanel;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * The scores column round-trips through Hibernate's JSON mapper — Jackson 2 with the modules on the classpath, not
 * the app's Jackson 3. A helper named {@code isEmpty()} once shipped on this record: the mapper wrote it as an "empty"
 * property, then refused to read it back when Hibernate copied the column, so the first save with a score answered 500.
 */
class CriterionScoreJsonTest {

    private final ObjectMapper mapper = new ObjectMapper().findAndRegisterModules();

    @Test
    @DisplayName("a stored score is its seven components and nothing else, and reads back as written")
    void roundTripsThroughHibernatesMapper() throws Exception {
        List<CriterionScore> scores = List.of(
                new CriterionScore(CompetencyPanel.TECHNICAL, "Treasury", 60, 8, "Ran group treasury",
                        List.of(new EvidenceSource(EvidenceSourceKind.NOTE, UUID.randomUUID(),
                                Instant.parse("2026-09-16T09:00:00Z"))), false),
                CriterionScore.lackingEvidence(CompetencyPanel.BEHAVIOURAL, "Leadership", 100));

        String json = mapper.writeValueAsString(scores);

        List<String> stored = new java.util.ArrayList<>();
        mapper.readTree(json).get(0).fieldNames().forEachRemaining(stored::add);
        assertThat(stored).containsExactlyInAnyOrder("panel", "name", "weight", "score", "evidence", "sources",
                "insufficientEvidence");
        List<String> source = new java.util.ArrayList<>();
        mapper.readTree(json).get(0).get("sources").get(0).fieldNames().forEachRemaining(source::add);
        assertThat(source).as("a source stores what it points at, never a name").containsExactly("kind", "refId", "at");
        assertThat(mapper.readValue(json, new TypeReference<List<CriterionScore>>() {})).isEqualTo(scores);
    }

    @Test
    @DisplayName("the label a source stored while #1469 was in review is ignored on read")
    void anOlderStoredLabelIsIgnored() throws Exception {
        UUID noteId = UUID.randomUUID();
        CriterionScore read = mapper.readValue("""
                {"panel":"BEHAVIOURAL","name":"Leadership","weight":100,"score":6,"evidence":"A note records it",
                 "sources":[{"kind":"NOTE","refId":"%s","label":"Note · Yara Haddad","at":"2026-09-16T09:00:00Z"}],
                 "insufficientEvidence":false}""".formatted(noteId), CriterionScore.class);

        assertThat(read.sources()).containsExactly(new EvidenceSource(EvidenceSourceKind.NOTE, noteId,
                Instant.parse("2026-09-16T09:00:00Z")));
    }

    @Test
    @DisplayName("a score stored before #1469 reads back with no sources and no insufficient-evidence mark")
    void anOlderScoreReadsBack() throws Exception {
        CriterionScore read = mapper.readValue("""
                {"panel":"TECHNICAL","name":"Treasury","weight":60,"score":8,"evidence":"Ran group treasury"}""",
                CriterionScore.class);

        assertThat(read).isEqualTo(new CriterionScore(CompetencyPanel.TECHNICAL, "Treasury", 60, 8,
                "Ran group treasury"));
        assertThat(read.sources()).isEmpty();
        assertThat(read.insufficientEvidence()).isFalse();
    }

    @Test
    @DisplayName("a report round-trips with what each section rests on, and one stored before reads back without")
    void aReportRoundTrips() throws Exception {
        ScorecardReport report = new ScorecardReport("Career.", null, null, null, null)
                .withEvidence(new ReportSectionEvidence(ScorecardReportSection.CAREER_SUMMARY,
                        List.of(new EvidenceSource(EvidenceSourceKind.PROFILE, null, null)), false))
                .withEvidence(ReportSectionEvidence.lacking(ScorecardReportSection.MOTIVATION));

        assertThat(mapper.readValue(mapper.writeValueAsString(report), ScorecardReport.class)).isEqualTo(report);
        assertThat(mapper.readValue("{\"careerSummary\":\"Career.\",\"motivation\":null}", ScorecardReport.class))
                .isEqualTo(new ScorecardReport("Career.", null, null, null, null));
    }
}
