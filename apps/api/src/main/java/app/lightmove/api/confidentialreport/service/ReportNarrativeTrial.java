package app.lightmove.api.confidentialreport.service;

import app.lightmove.api.confidentialreport.constant.NarrativePart;
import app.lightmove.api.core.llm.service.PromptTrial;
import java.util.EnumSet;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

/** The report narrative's Try it: an invented finance chief's CV, one call and one note. Nobody in them exists. */
@Component
@RequiredArgsConstructor
class ReportNarrativeTrial implements PromptTrial {

    private final ReportNarrativeWriter writer;

    @Override
    public String promptId() {
        return "confidential-report-narrative";
    }

    @Override
    public String inputName() {
        return "Finance chief, every part";
    }

    @Override
    public String inputDescription() {
        return "A fictional CV, two lines from a call and a panel note, asking for all four parts of the "
                + "evaluation. No workspace's data is used.";
    }

    @Override
    public String userMessageTemplate() {
        return ReportNarrativeWriter.USER_MESSAGE;
    }

    @Override
    public void run() {
        writer.write(FictionalReportCandidate.POSITION, EnumSet.allOf(NarrativePart.class),
                FictionalReportCandidate.CV, FictionalReportCandidate.TRANSCRIPT, FictionalReportCandidate.NOTE);
    }
}
