package app.lightmove.api.confidentialreport.service;

import app.lightmove.api.confidentialreport.model.ReportRole;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * An employer's roles as the review panel edits them, one line each:
 *
 * <pre>
 * Group Finance Director · 2019 – Present
 * Leads group finance across 14 operating companies.
 * - Refinanced USD 1.2bn of group debt.
 * Head of Financial Planning · 2015 – 2019
 * </pre>
 *
 * A line with " · " starts a role (its title, then its dates). A line starting "- " is an achievement of the role above
 * it. Any other line is the role's remit when it has none yet, and otherwise starts a role with no dates.
 */
final class CareerLines {

    static final String ROLE_SEPARATOR = " · ";
    private static final String ACHIEVEMENT = "- ";
    private static final Pattern BULLET = Pattern.compile("^[-•*–]\\s*");
    private static final Pattern RANGE = Pattern.compile("^(.*?)\\s+(?:-|–|—|to)\\s+(.*)$");

    /** One role as written: blank dates or remit are left out of its lines. */
    record Role(String title, String dates, String remit, List<String> achievements) {

        Role {
            achievements = achievements == null ? List.of() : List.copyOf(achievements);
        }
    }

    private CareerLines() {
    }

    static String write(List<Role> roles) {
        List<String> lines = new ArrayList<>();
        for (Role role : roles) {
            String heading = oneLine(role.title()).replace(ROLE_SEPARATOR, ", ");
            String dates = oneLine(role.dates());
            lines.add(dates.isEmpty() ? heading : heading + ROLE_SEPARATOR + dates);
            String remit = oneLine(role.remit()).replace(ROLE_SEPARATOR, ", ");
            if (!remit.isEmpty()) {
                lines.add(remit);
            }
            role.achievements().stream().map(CareerLines::oneLine).filter(line -> !line.isEmpty())
                    .forEach(line -> lines.add(ACHIEVEMENT + line));
        }
        return String.join("\n", lines);
    }

    static List<ReportRole> read(String text) {
        List<ReportRole> roles = new ArrayList<>();
        Draft current = null;
        for (String raw : (text == null ? "" : text).split("\\R")) {
            String line = raw.strip();
            if (line.isEmpty()) {
                continue;
            }
            Matcher bullet = BULLET.matcher(line);
            if (bullet.find() && current != null) {
                String achievement = line.substring(bullet.end()).strip();
                if (!achievement.isEmpty()) {
                    current.achievements.add(achievement);
                }
                continue;
            }
            int separator = line.indexOf(ROLE_SEPARATOR.strip());
            if (separator >= 0) {
                current = start(roles, current, line.substring(0, separator).strip(),
                        line.substring(separator + 1).strip());
            } else if (current != null && current.remit.isEmpty() && current.achievements.isEmpty()) {
                current.remit = line;
            } else {
                current = start(roles, current, line, "");
            }
        }
        if (current != null) {
            roles.add(current.toRole());
        }
        return roles;
    }

    /**
     * The years an employer spans, from its roles newest first: the oldest role's start to the newest's end. A role's
     * dates that are not a range leave the span to whichever single role there is.
     */
    static String spanOf(List<ReportRole> roles) {
        if (roles.isEmpty()) {
            return "";
        }
        if (roles.size() == 1) {
            return roles.getFirst().dates();
        }
        Matcher newest = RANGE.matcher(roles.getFirst().dates());
        Matcher oldest = RANGE.matcher(roles.getLast().dates());
        if (!newest.matches() || !oldest.matches()) {
            return "";
        }
        return oldest.group(1).strip() + " – " + newest.group(2).strip();
    }

    private static Draft start(List<ReportRole> roles, Draft current, String title, String dates) {
        if (current != null) {
            roles.add(current.toRole());
        }
        return new Draft(title, dates);
    }

    private static String oneLine(String text) {
        return text == null ? "" : text.replaceAll("\\s+", " ").strip();
    }

    private static final class Draft {
        private final String title;
        private final String dates;
        private String remit = "";
        private final List<String> achievements = new ArrayList<>();

        private Draft(String title, String dates) {
            this.title = title;
            this.dates = dates;
        }

        private ReportRole toRole() {
            return new ReportRole(dates, title, remit, achievements);
        }
    }
}
