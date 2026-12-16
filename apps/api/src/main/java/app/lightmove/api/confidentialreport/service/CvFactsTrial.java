package app.lightmove.api.confidentialreport.service;

import app.lightmove.api.core.llm.service.PromptTrial;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

/** The CV facts read's Try it: an invented finance chief's CV. Nobody in it exists. */
@Component
@RequiredArgsConstructor
class CvFactsTrial implements PromptTrial {

    private final CvFactsReader reader;

    @Override
    public String promptId() {
        return "confidential-report-cv-facts";
    }

    @Override
    public String inputName() {
        return "Finance chief CV";
    }

    @Override
    public String inputDescription() {
        return "A fictional CV with two employers, three roles, a degree, a qualification and two languages. "
                + "No workspace's data is used.";
    }

    @Override
    public String userMessageTemplate() {
        return CvFactsReader.USER_MESSAGE;
    }

    @Override
    public void run() {
        reader.read(FictionalReportCandidate.CV);
    }
}
