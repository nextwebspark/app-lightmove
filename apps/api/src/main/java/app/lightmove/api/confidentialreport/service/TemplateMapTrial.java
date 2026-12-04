package app.lightmove.api.confidentialreport.service;

import app.lightmove.api.core.llm.service.PromptTrial;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

/** The template map's Try it: an invented firm's one-page report template. Nobody in it exists. */
@Component
@RequiredArgsConstructor
class TemplateMapTrial implements PromptTrial {

    private final TemplateMapReader reader;

    @Override
    public String promptId() {
        return "confidential-report-template-map";
    }

    @Override
    public String inputName() {
        return "One-page report template";
    }

    @Override
    public String inputDescription() {
        return "A fictional firm's template: a details table with example values, a career table repeated per "
                + "employer, a guidance passage and a five-level rating table. No workspace's data is used.";
    }

    @Override
    public String userMessageTemplate() {
        return TemplateMapReader.USER_MESSAGE;
    }

    @Override
    public void run() {
        reader.read(FictionalReportTemplate.docx(), null);
    }
}
