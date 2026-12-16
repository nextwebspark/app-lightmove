package app.lightmove.api.confidentialreport.service;

import app.lightmove.api.confidentialreport.model.TemplatePartJob;
import app.lightmove.api.core.llm.service.PromptTrial;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

/** The template parts' Try it: an invented candidate, and parts an invented firm's template might ask for. */
@Component
@RequiredArgsConstructor
class TemplatePartsTrial implements PromptTrial {

    private final TemplatePartsWriter writer;

    @Override
    public String promptId() {
        return "confidential-report-template-parts";
    }

    @Override
    public String inputName() {
        return "Parts of a firm's template";
    }

    @Override
    public String inputDescription() {
        return "A fictional candidate's CV, a call and a note, and three parts a firm's template asks for: interests, "
                + "and a reason for leaving per employer. No workspace's data is used.";
    }

    @Override
    public String userMessageTemplate() {
        return TemplatePartsWriter.USER_MESSAGE;
    }

    @Override
    public void run() {
        writer.write(FictionalReportCandidate.POSITION, "en", List.of(
                new TemplatePartJob("p1", "Interests", "The candidate's interests outside work, in a few words.",
                        null),
                new TemplatePartJob("p2", "Reason for leaving", "Why the candidate left this employer, in one line.",
                        "Employer: Cedarway Group (2013 – 2017)")),
                FictionalReportCandidate.CV, FictionalReportCandidate.TRANSCRIPT, FictionalReportCandidate.NOTE);
    }
}
