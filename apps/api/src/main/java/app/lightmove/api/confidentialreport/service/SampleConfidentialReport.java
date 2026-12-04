package app.lightmove.api.confidentialreport.service;

import app.lightmove.api.confidentialreport.model.ConfidentialReport;
import app.lightmove.api.confidentialreport.model.ReportCompetencies;
import app.lightmove.api.confidentialreport.model.ReportCompetency;
import app.lightmove.api.confidentialreport.model.ReportCompetencyGroup;
import app.lightmove.api.confidentialreport.model.ReportConsultant;
import app.lightmove.api.confidentialreport.model.ReportEmployer;
import app.lightmove.api.confidentialreport.model.ReportEvaluation;
import app.lightmove.api.confidentialreport.model.ReportFact;
import app.lightmove.api.confidentialreport.model.ReportPackage;
import app.lightmove.api.confidentialreport.model.ReportPosition;
import app.lightmove.api.confidentialreport.model.ReportRole;
import app.lightmove.api.confidentialreport.model.ReportStudy;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

/**
 * A report on a fictional candidate, every part filled, which settings preview a template's branding with. Alex
 * Morgan and every employer and school here are made up; the consultant is whoever looks at the preview.
 */
final class SampleConfidentialReport {

    private SampleConfidentialReport() {
    }

    static ConfidentialReport of(LocalDate date, String clientLabel, ReportConsultant consultant) {
        return new ConfidentialReport(date,
                new ReportPosition("Chief Financial Officer", clientLabel, "Group Finance"),
                consultant,
                "Alex Morgan",
                List.of(new ReportFact("Current role", "Group Finance Director, Harbourline Holdings"),
                        new ReportFact("Location", "Abu Dhabi, United Arab Emirates"),
                        new ReportFact("Languages", "English, Arabic"),
                        new ReportFact("Contact", "alex.morgan@example.com · +971 50 000 0000"),
                        new ReportFact("Notice period", "3 months"),
                        new ReportFact("Available from", "From January 2027"),
                        new ReportFact("Mobility", "Open to relocating within the region")),
                new ReportPackage("AED", 1_450_000L, 580_000L, 560_000L, 1_010_000L, 1_700_000L, 4_000_000L,
                        "Figures as the candidate stated them to the consultant, before tax."),
                List.of(new ReportEmployer("Harbourline Holdings", "2018 – Present", List.of(
                                new ReportRole("Mar 2022 – Present", "Group Finance Director",
                                        "Group treasury, tax and corporate finance across a construction and"
                                                + " automotive portfolio.",
                                        List.of("Led the 2023 refinancing of the group's debt.",
                                                "Restructured the financing of the international assets.")),
                                new ReportRole("Jan 2018 – Feb 2022", "Head of Corporate Finance",
                                        "Corporate finance, M&A and funding for the operating companies.", List.of()))),
                        new ReportEmployer("Cedarway Group", "2013 – 2017", List.of(
                                new ReportRole("2013 – 2017", "VP Finance",
                                        "Financial planning, reporting and the group's IFRS conversion.", List.of())))),
                List.of(new ReportStudy("2015 – 2017", "Westbrook Business School", "Executive MBA"),
                        new ReportStudy("2003 – 2007", "Northfield University", "BSc Accounting")),
                List.of(new ReportStudy("2009", "Chartered accountant", "A professional accounting body's membership")),
                new ReportEvaluation(
                        List.of("Group Finance Director at Harbourline Holdings since 2022, running group treasury, tax"
                                + " and corporate finance across a construction and automotive portfolio. Led the 2023"
                                + " refinancing; previously at Cedarway Group."),
                        List.of("Group treasury and capital-markets leadership, including the 2023 refinancing.",
                                "Thirteen years of finance leadership in diversified family groups.",
                                "IFRS and corporate-finance depth: a chartered accountant with an Executive MBA."),
                        List.of("Measured and data-led: sets out the numbers before the recommendation, and is direct"
                                + " with boards and lenders.",
                                "Influence with stakeholders outside finance was less evident in interview and is worth"
                                        + " exploring with the panel."),
                        List.of("Looking for a group CFO remit with full ownership of capital allocation and investor"
                                + " relations. Open to relocating within the region, and available from January 2027"
                                + " after a three-month notice period.")),
                new ReportCompetencies(
                        "Scored out of 10 against the competencies in the position's brief, weighted as agreed for this"
                                + " appointment.",
                        new BigDecimal("70.2"),
                        List.of(new ReportCompetencyGroup("Technical", 60, new BigDecimal("42.0"), List.of(
                                        new ReportCompetency("Treasury and capital markets", 35, BigDecimal.valueOf(8)),
                                        new ReportCompetency("Financial planning and analysis", 35, BigDecimal.valueOf(6)),
                                        new ReportCompetency("Risk and controls", 30, BigDecimal.valueOf(7)))),
                                new ReportCompetencyGroup("Behavioural", 40, new BigDecimal("28.2"), List.of(
                                        new ReportCompetency("Strategic leadership", 30, BigDecimal.valueOf(8)),
                                        new ReportCompetency("Stakeholder influence", 25, BigDecimal.valueOf(6)),
                                        new ReportCompetency("Change management", 25, BigDecimal.valueOf(7)),
                                        new ReportCompetency("Resilience under ambiguity", 20, BigDecimal.valueOf(7)))))));
    }
}
