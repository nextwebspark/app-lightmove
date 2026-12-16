package app.lightmove.api.confidentialreport.service;

/** An invented finance chief's CV, a call and a note, for the report prompts' Try it. Nobody in them exists. */
final class FictionalReportCandidate {

    static final String POSITION = "Chief Financial Officer, Group Finance";

    static final String CV = """
            MARGOT ELLERY
            Dubai, United Arab Emirates

            PROFILE
            Finance leader with eighteen years in listed industrial groups across the Gulf and Europe.

            EXPERIENCE
            Harbourline Holdings, Dubai
            Group Finance Director, 2019 – Present
            Leads group finance across 14 operating companies and a team of 120.
            - Refinanced USD 1.2bn of group debt at 140 basis points below the previous facility.
            - Took the treasury function from four banks to a single cash pool.
            Head of Financial Planning, 2015 – 2019
            Built the five-year planning cycle used by the board.

            Carrow & Finch, London
            Audit Manager, 2008 – 2015
            Ran audits of FTSE 250 industrial clients.

            EDUCATION
            University of Leeds, BSc Accounting and Finance, 2004 – 2007

            TRAINING
            ACCA, Fellow, 2012

            LANGUAGES
            English (native), French (professional working)
            """;

    static final String TRANSCRIPT = """
            Call on 2 November 2026
            [04:12] Margot Ellery: What I enjoy most is building a finance team that the operating companies trust.
            [09:40] Margot Ellery: I want a seat where finance shapes the strategy rather than reporting on it.
            """;

    static final String NOTE = "Calm under pressure in the panel; asked sharp questions about the capital plan.";

    private FictionalReportCandidate() {}
}
