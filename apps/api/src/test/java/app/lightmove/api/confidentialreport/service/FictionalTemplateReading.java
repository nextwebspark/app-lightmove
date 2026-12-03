package app.lightmove.api.confidentialreport.service;

import app.lightmove.api.confidentialreport.service.TemplateMapChecks.ModelAnswer;
import app.lightmove.api.confidentialreport.service.TemplateMapChecks.ModelPart;
import app.lightmove.api.confidentialreport.service.TemplateMapChecks.ModelRating;
import app.lightmove.api.confidentialreport.service.TemplateMapChecks.ModelRepeat;
import app.lightmove.api.confidentialreport.service.TemplateMapChecks.ModelSection;
import java.util.List;

/** What the model might answer for {@link FictionalReportTemplate}, two of its parts naming places not in it. */
final class FictionalTemplateReading {

    static final List<ModelPart> PARTS = List.of(part("d.p3", null, "value", "candidate.name", "Name", true),
            new ModelPart("d.p5", null, "value", "candidate.age", null, null, "Born", false, "notDisclosed", List.of(),
                    true),
            part("d.p7", null, "value", "candidate.location", "Location", true),
            part("d.p9", null, "value", "candidate.noticePeriod", "Notice period", true),
            part("d.p11", null, "value", "package.current.total", "Current package", false),
            part("d.p13", null, "value", "career.employers.span", "Dates", true),
            part("d.p14", null, "value", "career.employers.name", "Company", true),
            part("d.p16", null, "value", "career.employers.roles.title", "Job title", true),
            new ModelPart("d.p18", null, "list", "career.employers.roles.achievements", null, null, "Achievements",
                    true, "hide", List.of("d.p20"), true),
            new ModelPart("d.p22", null, "narrative", "evaluation.motivation", null, null, "Motivation", true, "hide",
                    List.of(), true),
            new ModelPart("d.p23", "xxx", "narrative", "custom", "Hobbies", "The candidate's hobbies, in a few words.",
                    "Hobbies", true, "hide", List.of(), false),
            part("d.p999", null, "value", "candidate.name", "Nowhere", true),
            part("d.p7", "Nairobi", "value", "candidate.location", "Not there", true));

    static final ModelAnswer READING = reading(PARTS, true);

    private FictionalTemplateReading() {
    }

    static ModelAnswer reading(List<ModelPart> parts, boolean careerSure) {
        return new ModelAnswer("en",
                List.of(new ModelSection("CANDIDATE REPORT", "d.p1"), new ModelSection("CAREER", "d.p12"),
                        new ModelSection("MOTIVATION", "d.p21"), new ModelSection("COMPETENCIES", "d.p24")),
                parts,
                List.of(new ModelRepeat("career.employers", "d.t2.r1", "d.t2.r4", null, careerSure),
                        new ModelRepeat("career.employers.roles", "d.t2.r2", "d.t2.r3", null, true),
                        new ModelRepeat("education.schools", "d.t9.r1", "d.t9.r2", null, true)),
                List.of(),
                new ModelRating("d.t3.r2", "d.t3.r4", 1, List.of(2, 3, 4, 5, 6), "columnMark", "X",
                        List.of("Low", "", "", "", "High"), true, false));
    }

    static ModelAnswer onlyParts(ModelPart... parts) {
        return new ModelAnswer("en", List.of(), List.of(parts), List.of(), List.of(), null);
    }

    static ModelPart part(String paragraph, String replace, String kind, String field, String asks, boolean sure) {
        return new ModelPart(paragraph, replace, kind, field, null, null, asks, false, null, List.of(), sure);
    }
}
