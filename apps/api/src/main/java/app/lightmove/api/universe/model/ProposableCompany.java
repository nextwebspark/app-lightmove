package app.lightmove.api.universe.model;

/** A company a proposal may put forward, every field copied from the universe row or the researched page. */
public record ProposableCompany(String apolloAccountId, String linkedinSlug, String companyName, String country,
                                Integer employees, String logoUrl, String operates, String mandateStage) {

    public boolean alreadyInMandate() {
        return mandateStage != null;
    }

    public ProposableCompany inMandateAs(String stageToken) {
        return new ProposableCompany(apolloAccountId, linkedinSlug, companyName, country, employees, logoUrl,
                operates, stageToken);
    }
}
