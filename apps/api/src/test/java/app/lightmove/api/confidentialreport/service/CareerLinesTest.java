package app.lightmove.api.confidentialreport.service;

import static org.assertj.core.api.Assertions.assertThat;

import app.lightmove.api.confidentialreport.model.ReportRole;
import java.util.List;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** The career lines the review panel edits, read back into the roles the report draws. */
class CareerLinesTest {

    @Test
    @DisplayName("what is written reads back as the same roles, remits and achievements")
    void writtenLinesReadBack() {
        List<CareerLines.Role> roles = List.of(
                new CareerLines.Role("Group Finance Director", "2019 – Present", "Leads group finance.",
                        List.of("Refinanced the group's debt.", "One cash pool.")),
                new CareerLines.Role("Head of Financial Planning", "2015 – 2019", "", List.of()));

        assertThat(CareerLines.read(CareerLines.write(roles))).containsExactly(
                new ReportRole("2019 – Present", "Group Finance Director", "Leads group finance.",
                        List.of("Refinanced the group's debt.", "One cash pool.")),
                new ReportRole("2015 – 2019", "Head of Financial Planning", "", List.of()));
    }

    @Test
    @DisplayName("a researcher's own lines: a plain line after a role's remit starts the next role, any bullet counts")
    void aResearchersLinesAreRead() {
        assertThat(CareerLines.read("""
                Chief Financial Officer
                Runs finance for the group.
                • Took the group public.

                Finance Director · 2012 – 2016
                * Built the team.
                """)).containsExactly(
                new ReportRole("", "Chief Financial Officer", "Runs finance for the group.",
                        List.of("Took the group public.")),
                new ReportRole("2012 – 2016", "Finance Director", "", List.of("Built the team.")));
    }

    @Test
    @DisplayName("an employer spans from its oldest role's start to its newest's end")
    void anEmployerSpansItsRoles() {
        List<ReportRole> roles = List.of(new ReportRole("Mar 2022 – Present", "A", "", List.of()),
                new ReportRole("Jan 2018 – Feb 2022", "B", "", List.of()));

        assertThat(CareerLines.spanOf(roles)).isEqualTo("Jan 2018 – Present");
        assertThat(CareerLines.spanOf(roles.subList(0, 1))).isEqualTo("Mar 2022 – Present");
        assertThat(CareerLines.spanOf(List.of(new ReportRole("2019", "A", "", List.of()),
                new ReportRole("2015 – 2019", "B", "", List.of())))).isEmpty();
    }

    @Test
    @DisplayName("a separator inside a title or remit is not mistaken for a new role")
    void aSeparatorInsideATitleIsKept() {
        String written = CareerLines.write(List.of(new CareerLines.Role("Finance · Treasury Director", "2019",
                "Treasury · tax · audit", List.of())));

        assertThat(CareerLines.read(written)).containsExactly(
                new ReportRole("2019", "Finance, Treasury Director", "Treasury, tax, audit", List.of()));
    }
}
