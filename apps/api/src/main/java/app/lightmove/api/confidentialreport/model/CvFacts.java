package app.lightmove.api.confidentialreport.model;

import java.util.List;

/** What a CV states, each item found in it word for word; nothing where nothing was read. */
public record CvFacts(CvRole currentRole, List<CvLanguage> languages, List<CvEmployer> employers,
                      List<CvStudy> education, List<CvStudy> training) {

    public static final CvFacts NONE = new CvFacts(null, List.of(), List.of(), List.of(), List.of());

    public CvFacts {
        languages = List.copyOf(languages);
        employers = List.copyOf(employers);
        education = List.copyOf(education);
        training = List.copyOf(training);
    }
}
