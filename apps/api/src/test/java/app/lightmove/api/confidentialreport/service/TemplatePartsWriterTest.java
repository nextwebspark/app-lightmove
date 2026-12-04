package app.lightmove.api.confidentialreport.service;

import static org.assertj.core.api.Assertions.assertThat;

import app.lightmove.api.StubChatModel;
import app.lightmove.api.TestLlmCallPolicy;
import app.lightmove.api.confidentialreport.model.TemplatePartJob;
import app.lightmove.api.confidentialreport.model.WrittenPart;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** A firm's template parts, kept only where grounded in what may be quoted and saying nothing held back. */
class TemplatePartsWriterTest {

    private static final List<TemplatePartJob> JOBS = List.of(
            new TemplatePartJob("p1", "Interests", "The candidate's interests outside work.", null),
            new TemplatePartJob("p2", "Reason for leaving", "Why they left, in one line.", null),
            new TemplatePartJob("p3", "Personal", "A line on the person.", null));

    private final StubChatModel model = new StubChatModel();
    private final TemplatePartsWriter writer = new TemplatePartsWriter(TestLlmCallPolicy.promptsOver(model));

    @Test
    @DisplayName("a part stating a person's family is dropped, and one quoting our own call heading grounds nothing")
    void keepsOnlyGroundedPartsThatSayNothingHeldBack() {
        model.answerWith("""
                {"parts":[
                  {"id":"p1","text":"Building finance teams.",
                   "sources":[{"from":"Call","quote":"building a finance team that the operating companies trust"}]},
                  {"id":"p2","text":"Invented.","sources":[{"from":"Call","quote":"Call of 2 Nov 2026"}]},
                  {"id":"p3","text":"Married with two children.",
                   "sources":[{"from":"CV","quote":"Group Finance Director, 2019 – Present"}]}]}
                """);

        Map<String, WrittenPart> written = writer.write(FictionalReportCandidate.POSITION, "en", JOBS,
                FictionalReportCandidate.CV, "Call of 2 Nov 2026\n04:12 Margot Ellery: What I enjoy most is building"
                        + " a finance team that the operating companies trust.", "");

        assertThat(written).containsOnlyKeys("p1");
    }

    @Test
    @DisplayName("with no CV the prompt says so, and its line is never quotable")
    void withNoCvTheRecordsCareerIsFramedAsTheRecord() {
        model.answerWith("""
                {"parts":[
                  {"id":"p1","text":"No CV, so anything.",
                   "sources":[{"from":"CV","quote":"No CV was chosen. The career on the record:"}]},
                  {"id":"p2","text":"Led finance at group level.",
                   "sources":[{"from":"Record","quote":"Group Finance Director, Harbourline Holdings"}]}]}
                """);

        Map<String, WrittenPart> written = writer.writeWithoutCv(FictionalReportCandidate.POSITION, "en", JOBS,
                "- Group Finance Director, Harbourline Holdings, 2019 – Present", "", "");

        assertThat(written).containsOnlyKeys("p2");
        assertThat(model.prompts().getFirst().getUserMessage().getText())
                .contains("No CV was chosen. The career on the record:\n- Group Finance Director");
    }
}
